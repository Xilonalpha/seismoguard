import hashlib
import http.client
import os
import socket
import struct
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path

class RelayTest(unittest.TestCase):
    def test_roundtrip(self):
        with tempfile.TemporaryDirectory() as tmp:
            with socket.socket() as sock:
                sock.bind(("127.0.0.1",0))
                port=sock.getsockname()[1]
            token="a"*40
            env=dict(os.environ,PORT=str(port),SEISMOGUARD_RELAY_TOKEN=token,
                     SEISMOGUARD_RELAY_DB=str(Path(tmp)/"relay.db"))
            p=subprocess.Popen([sys.executable,str(Path(__file__).with_name("research_relay.py"))],env=env)
            try:
                def post(data,auth=token):
                    c=http.client.HTTPConnection("127.0.0.1",port,timeout=2)
                    try:
                        c.request("POST","/research",data,{"Authorization":"Bearer "+auth,
                            "Content-Type":"application/octet-stream"})
                        r=c.getresponse()
                        return r.status,r.read()
                    finally:
                        c.close()
                for _ in range(50):
                    try:
                        post(b"SGPOLL1:0")
                        break
                    except OSError:
                        time.sleep(.1)
                else:
                    self.fail("Relay did not start")
                self.assertEqual(post(b"test","bad")[0],401)
                self.assertEqual(post(b"SGPOLL1:0"),(200,b"SGR1"))
                payload=b"synthetic protocol test"
                expected=hashlib.sha256(payload).hexdigest().encode()
                self.assertEqual(post(payload),(200,expected))
                self.assertEqual(post(payload),(200,expected))
                status,body=post(b"SGPOLL1:0")
                self.assertEqual(status,200)
                self.assertEqual(body[:4],b"SGR1")
                ident,n=struct.unpack(">QI",body[4:16])
                self.assertEqual(n,len(payload))
                self.assertEqual(body[16:],payload)
                self.assertEqual(post(f"SGPOLL1:{ident}".encode()),(200,b"SGR1"))
                self.assertEqual(post(b"SGPOLL1:-1")[0],400)
            finally:
                p.terminate()
                p.wait(timeout=5)

if __name__=="__main__":
    unittest.main()
