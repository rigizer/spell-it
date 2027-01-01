"""GitHub 러너(외부망)에서 중계 서버가 응답하는지 확인한다. 호스트 이름과 IP 는 출력하지 않는다."""
import os, socket, struct, sys, time
from urllib.parse import urlsplit

PORT = 23478


def stun(host, port, kind):
    txid = os.urandom(12)
    req = struct.pack("!HHI", 1, 0, 0x2112A442) + txid
    try:
        addr = socket.getaddrinfo(host, port, socket.AF_INET)[0][4]
    except OSError as e:
        return f"이름 조회 실패({type(e).__name__})"
    last = "응답 없음"
    for _ in range(4):
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM if kind == "udp" else socket.SOCK_STREAM)
        s.settimeout(4)
        t = time.time()
        try:
            s.connect(addr)
            s.sendall(req)
            r = s.recv(2048)
            if len(r) >= 20 and r[:2] == b"\x01\x01" and r[8:20] == txid:
                return f"응답함 ({(time.time() - t) * 1000:.0f}ms)"
            last = "STUN 이 아닌 응답" if r else "응답 없이 연결 종료"
        except OSError as e:
            last = f"응답 없음({type(e).__name__})"
        finally:
            s.close()
        time.sleep(1)
    return last


def ips(host):
    try:
        return {a[4][0] for a in socket.getaddrinfo(host, None, socket.AF_INET)}
    except OSError:
        return set()


site = os.environ["SITE"].strip()
host = urlsplit(site if "//" in site else "//" + site).hostname
print(f"::add-mask::{host}")
site_ips, ssh_ips = ips(host), ips(os.environ["SSH_HOST"].strip())
for ip in site_ips | ssh_ips:
    print(f"::add-mask::{ip}")
sys.stdout.flush()
print("OUT 사이트 주소와 서버 접속 주소가 같은 IP:", "yes" if site_ips & ssh_ips else "no")
for h, p in (("stun.l.google.com", 19302), ("stun.cloudflare.com", 3478)):
    print(f"OUT 대조군 UDP {h}: {stun(h, p, 'udp')}")
print(f"OUT 대조군 TCP stun.cloudflare.com: {stun('stun.cloudflare.com', 3478, 'tcp')}")
print(f"OUT 외부 → 사이트 UDP {PORT}: {stun(host, PORT, 'udp')}")
print(f"OUT 외부 → 사이트 TCP {PORT}: {stun(host, PORT, 'tcp')}")
