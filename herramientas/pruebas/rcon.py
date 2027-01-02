import os,socket,struct,sys
s=socket.create_connection(("127.0.0.1",int(os.environ.get("RCON",25575))),5) # RCON: el puerto, si hay dos servidores de pruebas a la vez
def e(i,t,b):
    d=struct.pack("<ii",i,t)+b.encode()+b"\0\0"; s.sendall(struct.pack("<i",len(d))+d)
    n=struct.unpack("<i",s.recv(4))[0]; r=b""
    while len(r)<n: r+=s.recv(n-len(r))
    return r[8:-2].decode("utf8","replace")
e(1,3,"x")
for c in sys.argv[1:]: print(">",c,"\n ",e(2,2,c))
