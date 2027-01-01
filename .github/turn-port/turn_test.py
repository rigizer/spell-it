"""서버 자신의 내부망 주소로 중계 서버를 시험한다. 주소, 비밀값, 임시 계정은 출력하지 않는다."""
import base64, hashlib, hmac, os, socket, struct, sys, time
from pathlib import Path

PORT, COOKIE, EXTERNAL = 23478, 0x2112A442, "203.0.113.77"  # 예시용 주소(compose.yml 의 external-ip)
sys.excepthook = lambda t, v, tb: print(f"OUT 시험 중 오류: {t.__name__} (줄 {tb.tb_lineno})")

with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
    s.connect(("192.0.2.1", 9))  # 패킷은 나가지 않는다
    LAN = s.getsockname()[0]
secret = [l[12:] for l in (Path.home() / "Desktop/docker/spell-it/.env").read_text().splitlines() if l.startswith("TURN_SECRET=")][-1].strip("\"'")
user = f"{int(time.time()) + 120}:porttest"
good = base64.b64encode(hmac.new(secret.encode(), user.encode(), hashlib.sha1).digest()).decode()


def attr(t, v):
    return struct.pack("!HH", t, len(v)) + v + b"\0" * (-len(v) % 4)


def xaddr(ip, port):
    return struct.pack("!BBHI", 0, 1, port ^ (COOKIE >> 16), struct.unpack("!I", socket.inet_aton(ip))[0] ^ COOKIE)


def parse(b):
    out, i = {}, 20
    while i + 4 <= len(b):
        t, n = struct.unpack("!HH", b[i:i + 4])
        out.setdefault(t, b[i + 4:i + 4 + n])
        i += 4 + n + (-n % 4)
    return out


class Client:
    def __init__(self, tcp=False, password=good):
        self.tcp, self.password, self.realm, self.nonce = tcp, password, None, None
        self.s = socket.socket(socket.AF_INET, socket.SOCK_STREAM if tcp else socket.SOCK_DGRAM)
        self.s.settimeout(3)
        self.s.connect((LAN, PORT))

    def recv(self):
        if not self.tcp:
            return self.s.recv(4096)
        b = b""
        while len(b) < 20 or len(b) < 20 + struct.unpack("!H", b[2:4])[0]:
            d = self.s.recv(4096)
            if not d:
                raise ConnectionError
            b += d
        return b

    def call(self, method, attrs=b"", auth=True):
        for _ in range(3):
            tx, body = os.urandom(12), attrs
            head = lambda n: struct.pack("!HHI", method, n, COOKIE) + tx
            if auth and self.realm:
                body += attr(6, user.encode()) + attr(0x14, self.realm) + attr(0x15, self.nonce)
                key = hashlib.md5(user.encode() + b":" + self.realm + b":" + self.password.encode()).digest()
                body += attr(8, hmac.new(key, head(len(body) + 24) + body, hashlib.sha1).digest())
            self.s.sendall(head(len(body)) + body)
            try:
                while True:
                    r = self.recv()
                    if r[8:20] == tx:
                        break
            except TimeoutError:
                continue
            a = parse(r)
            if r[0] & 1 and not r[1] & 0x10:
                return 0, a
            code = a[9][2] * 100 + a[9][3]
            if code in (401, 438) and auth and (code == 438 or not self.realm):
                self.realm, self.nonce = a.get(0x14, self.realm), a[0x15]
                continue
            return code, a
        return "응답 없음", {}

    def allocate(self):
        code, a = self.call(3, attr(0x19, bytes([17, 0, 0, 0])))
        self.relay = None
        if code == 0:
            v = a[0x16]
            self.relay = (socket.inet_ntoa(struct.pack("!I", struct.unpack("!I", v[4:8])[0] ^ COOKIE)), struct.unpack("!H", v[2:4])[0] ^ (COOKIE >> 16))
        return code

    def permit(self, ip, port=9):
        return self.call(8, attr(0x12, xaddr(ip, port)))[0]

    def send(self, peer, data):
        body = attr(0x12, xaddr(*peer)) + attr(0x13, data)
        self.s.sendall(struct.pack("!HHI", 0x16, len(body), COOKIE) + os.urandom(12) + body)

    def close(self):
        if getattr(self, "relay", None):
            self.call(4, attr(0xD, bytes(4)))
        self.s.close()


fails = 0


def check(name, got, want):
    global fails
    ok = got == want
    fails += not ok
    print(f"OUT [{'통과' if ok else '실패'}] {name}: {'성공' if got == 0 else got}", flush=True)


for tcp in (False, True):
    k = "TCP" if tcp else "UDP"
    c = Client(tcp); check(f"{k} 내부망 주소로 STUN 요청", c.call(1, auth=False)[0], 0); c.close()
    c = Client(tcp); check(f"{k} 계정 없이 할당 거부", c.call(3, attr(0x19, bytes([17, 0, 0, 0])), auth=False)[0], 401); c.close()
    c = Client(tcp, "wrong"); check(f"{k} 잘못된 계정 거부", c.allocate(), 401); c.close()
    a, b = Client(tcp), Client(tcp)
    check(f"{k} 임시 계정으로 할당", a.allocate(), 0)
    check(f"{k} 두 번째 할당", b.allocate(), 0)
    if a.relay and b.relay:
        check(f"{k} 중계 주소가 예시용 주소", a.relay[0] == EXTERNAL and 49160 <= a.relay[1] <= 49359, True)
        for name, ip in (("공인 주소", "1.1.1.1"), ("서버의 내부망 주소", LAN), ("도커 게이트웨이", "10.213.178.1"), ("루프백", "127.0.0.1")):
            check(f"{k} 허용되지 않은 상대({name}) 거부", a.permit(ip), 403)
        check(f"{k} 중계 상대 허용(양쪽)", a.permit(*b.relay) or b.permit(*a.relay), 0)
        msg, got = os.urandom(32), None
        for _ in range(3):
            a.send(b.relay, msg)
            try:
                got = parse(b.recv()).get(0x13)
                break
            except TimeoutError:
                pass
        check(f"{k} 두 접속자 사이 데이터 중계", got == msg, True)
    a.close(); b.close()
print(f"OUT 중계 시험 실패 수: {fails}")
sys.exit(bool(fails))
