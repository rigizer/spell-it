// 빌드 결과물 옆에 .gz 파일을 만들어 nginx gzip_static 으로 바로 전송한다
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const BUILD_DIR = path.resolve(__dirname, '../build');
const TARGET = /\.(json|js|css|glb|svg)$/;
const MIN_SIZE = 1024;

const walk = (dir) =>
  fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const file = path.join(dir, entry.name);
    return entry.isDirectory() ? walk(file) : [file];
  });

const mb = (size) => `${(size / 1024 / 1024).toFixed(2)}MB`;

for (const file of walk(BUILD_DIR)) {
  if (!TARGET.test(file) || fs.statSync(file).size < MIN_SIZE) continue;
  const source = fs.readFileSync(file);
  const compressed = zlib.gzipSync(source, { level: 9 });
  if (compressed.length >= source.length) continue;
  fs.writeFileSync(`${file}.gz`, compressed);
  if (source.length > 1024 * 1024) {
    console.log(`${path.relative(BUILD_DIR, file)}: ${mb(source.length)} -> ${mb(compressed.length)}`);
  }
}
