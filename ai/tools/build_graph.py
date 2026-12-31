"""densenet121.onnx(가중치 없는 계산 그래프)를 만드는 개발용 스크립트.

그래프에는 구조만 들어 있고, 각 가중치는 원본 .pth 파일 안의 위치(offset)를 가리킨다.
.pth 는 압축하지 않은 zip 이고 텐서는 little-endian float32 로 저장돼 있어 변환이 필요 없다.
따라서 이 그래프는 app 이 확인하는 SHA-256 과 정확히 같은 파일에만 쓸 수 있다.

    pip install onnx
    python tools/build_graph.py <원본 .pth> densenet121.onnx
"""
import collections
import pickle
import struct
import sys
import zipfile

import onnx
from onnx import TensorProto, helper


class _StateDictUnpickler(pickle.Unpickler):
    """텐서의 저장 위치와 모양만 읽는다. 허용 목록 밖의 이름은 거부한다."""

    def persistent_load(self, pid):
        _, storage_type, key, _, _ = pid
        return storage_type, key

    def find_class(self, module, name):
        allowed = {
            ("collections", "OrderedDict"): collections.OrderedDict,
            ("torch._utils", "_rebuild_tensor_v2"):
                lambda storage, offset, size, stride, *_: (*storage, offset, size, stride),
            ("torch", "FloatStorage"): "float32",
            ("torch", "LongStorage"): "int64",
        }
        return allowed[(module, name)]


def tensor_locations(path):
    """{이름: (모양, 파일 안의 byte offset)}"""
    result = {}
    with zipfile.ZipFile(path) as archive, open(path, "rb") as raw:
        root = archive.namelist()[0].split("/")[0]
        state = _StateDictUnpickler(archive.open(f"{root}/data.pkl")).load()
        for name, (kind, key, offset, size, stride) in state.items():
            if kind != "float32":  # num_batches_tracked: 추론에는 쓰지 않는다
                continue
            expected, step = [], 1
            for dim in reversed(size):
                expected.insert(0, step)
                step *= dim
            assert tuple(expected) == tuple(stride), f"연속 배치가 아님: {name}"
            info = archive.getinfo(f"{root}/data/{key}")
            assert info.compress_type == zipfile.ZIP_STORED
            raw.seek(info.header_offset)
            name_len, extra_len = struct.unpack("<HH", raw.read(30)[26:30])
            start = info.header_offset + 30 + name_len + extra_len + offset * 4
            result[name] = (list(size), start)
    return result


def build(path):
    locations = tensor_locations(path)
    nodes, initializers = [], []

    def weight(name):
        size, start = locations.pop(name)
        length = 4
        for dim in size:
            length *= dim
        tensor = TensorProto(name=name, data_type=TensorProto.FLOAT, dims=size)
        tensor.data_location = TensorProto.EXTERNAL
        for key, value in (("location", "weights.pth"), ("offset", start), ("length", length)):
            entry = tensor.external_data.add()
            entry.key, entry.value = key, str(value)
        initializers.append(tensor)
        return name

    def add(op, inputs, name, **attributes):
        nodes.append(helper.make_node(op, inputs, [name], name=name, **attributes))
        return name

    def conv(x, name, kernel, stride=1):
        pad = kernel // 2
        return add("Conv", [x, weight(f"{name}.weight")], f"{name}.out",
                   kernel_shape=[kernel] * 2, strides=[stride] * 2, pads=[pad] * 4)

    def norm_relu(x, name):
        keys = ("weight", "bias", "running_mean", "running_var")
        x = add("BatchNormalization", [x] + [weight(f"{name}.{key}") for key in keys],
                f"{name}.out", epsilon=1e-5)
        return add("Relu", [x], f"{name}.relu")

    x = norm_relu(conv("image", "features.conv0", 7, stride=2), "features.norm0")
    x = add("MaxPool", [x], "features.pool0.out",
            kernel_shape=[3, 3], strides=[2, 2], pads=[1] * 4)
    for block, layers in enumerate((6, 12, 24, 16), start=1):
        for layer in range(1, layers + 1):
            prefix = f"features.denseblock{block}.denselayer{layer}"
            y = conv(norm_relu(x, f"{prefix}.norm1"), f"{prefix}.conv1", 1)
            y = conv(norm_relu(y, f"{prefix}.norm2"), f"{prefix}.conv2", 3)
            x = add("Concat", [x, y], f"{prefix}.concat", axis=1)
        if block < 4:
            prefix = f"features.transition{block}"
            x = conv(norm_relu(x, f"{prefix}.norm"), f"{prefix}.conv", 1)
            x = add("AveragePool", [x], f"{prefix}.pool.out", kernel_shape=[2, 2], strides=[2, 2])
    x = norm_relu(x, "features.norm5")
    x = add("GlobalAveragePool", [x], "pooled")
    x = add("Flatten", [x], "flat")
    add("Gemm", [x, weight("classifier.weight"), weight("classifier.bias")], "logits", transB=1)
    assert not locations, f"쓰지 않은 가중치: {list(locations)}"

    image = helper.make_tensor_value_info("image", TensorProto.FLOAT, [1, 3, 224, 224])
    logits = helper.make_tensor_value_info("logits", TensorProto.FLOAT, [1, 4])
    graph = helper.make_graph(nodes, "densenet121", [image], [logits], initializers)
    return helper.make_model(graph, opset_imports=[helper.make_opsetid("", 17)], ir_version=8)


if __name__ == "__main__":
    onnx.save(build(sys.argv[1]), sys.argv[2])
