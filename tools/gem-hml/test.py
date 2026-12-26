"""New HTTPS boundary only. Disposable keys, loopback, synthetic IDs. No provider credentials."""
from pathlib import Path
import hashlib, hmac, http.client, os, secrets, shutil, socket, sqlite3, ssl, subprocess, sys, tempfile, time, uuid
from contextlib import ExitStack

here=Path(__file__).resolve().parent
repo=here.parents[1]
lab=repo/'labs/gem-pix'
cache=Path.home()/'.gradle/caches/modules-2/files-2.1'
os.umask(0o077)
env=dict(PATH=os.environ['PATH'],PIX_LAB_STORE_PASSWORD=secrets.token_hex(20),TEST_WEBHOOK=secrets.token_hex(32))
def run(*args):
    subprocess.run(args,cwd=root,env=env,check=True,stdout=subprocess.DEVNULL,timeout=40)

def cert(name):
    run("openssl","req","-new","-newkey","ec","-pkeyopt","ec_paramgen_curve:prime256v1","-x509","-days","1",
        "-nodes","-keyout",name+".key","-out",name+".crt","-subj","/CN="+name,
        "-addext","basicConstraints=critical,CA:FALSE","-addext","subjectAltName=IP:127.0.0.1",
        "-addext","extendedKeyUsage="+("serverAuth" if name=="server" else "clientAuth"))

def request(port,path,buyer=None,headers=None):
    tls=ssl.create_default_context(cafile=str(root/'server.crt'))
    if buyer:
        tls.load_cert_chain(root/(buyer+".crt"),root/(buyer+".key"))
    c=http.client.HTTPSConnection('127.0.0.1',port,timeout=6,context=tls)
    try:
        c.request("GET" if headers is None else "POST",path,headers=headers or {})
        r=c.getresponse()
        assert "no-store" in r.getheader("Cache-Control","")
        return r.status,r.read().decode()
    finally: c.close()

def mysql(root,stack):
    """Use only a fresh, randomly named local test schema. No shared defaults or accounts."""
    with socket.socket() as sock:
        sock.bind(("127.0.0.1",0))
        port=sock.getsockname()[1]
    password=secrets.token_hex(24)
    admin=secrets.token_hex(24)
    name="pix_lab_"+secrets.token_hex(6)
    init=root/"setup.sql"
    with sqlite3.connect(root/"wallet.db") as db:
        rows=db.execute("SELECT * FROM bbe_gem_operations").fetchall()
    init.write_text(f"""ALTER USER 'root'@'localhost' IDENTIFIED BY '{admin}';
CREATE DATABASE {name};
CREATE TABLE {name}.bbe_gem_operations(created_at BIGINT,id VARCHAR(36),source VARCHAR(64),balance_before BIGINT,balance_after BIGINT,player_uuid VARCHAR(36),status VARCHAR(32));
CREATE USER 'pixhistory'@'127.0.0.1' IDENTIFIED BY '{password}' REQUIRE SSL;
GRANT SELECT ON {name}.bbe_gem_operations TO 'pixhistory'@'127.0.0.1';
"""+"".join(f"INSERT INTO {name}.bbe_gem_operations VALUES {row};\n" for row in rows))
    options=["/usr/sbin/mysqld","--no-defaults","--datadir="+str(root/"db"),"--log-error="+str(root/"log.err"),
             "--skip-log-bin","--innodb-buffer-pool-size=32M","--performance-schema=OFF","--mysqlx=OFF",
             "--secure-file-priv=NULL","--tmpdir="+str(root)]
    subprocess.run(options+["--initialize-insecure"],check=True,timeout=60)
    run("openssl","req","-newkey","rsa:2048","-nodes","-keyout","mysql.key","-out","mysql.csr","-subj","/CN=127.0.0.1")
    (root/"san").write_text("subjectAltName=IP:127.0.0.1\nextendedKeyUsage=serverAuth\n")
    run("openssl","x509","-req","-in","mysql.csr","-CA","db/ca.pem","-CAkey","db/ca-key.pem","-CAcreateserial",
        "-extfile","san","-days","1","-out","mysql.pem")
    run("keytool","-importcert","-noprompt","-storetype","PKCS12","-keystore","mysql-ca.p12",
        "-storepass:env","PIX_LAB_STORE_PASSWORD","-alias","mysql","-file","db/ca.pem")
    options.extend(["--ssl-cert="+str(root/"mysql.pem"),"--ssl-key="+str(root/"mysql.key")])
    server=subprocess.Popen(options+["--bind-address=127.0.0.1","--skip-name-resolve","--port="+str(port),
        "--socket="+str(root/"mysql.sock"),"--pid-file="+str(root/"mysql.pid"),"--init-file="+str(init)])
    def stop():
        if server.poll() is None:
            client=root/"admin.cnf"
            client.write_text(f"[client]\nuser=root\npassword={admin}\n")
            subprocess.run(["mysqladmin","--defaults-file="+str(client),"--socket="+str(root/"mysql.sock"),
                "shutdown"],check=True,timeout=30)
        server.wait(timeout=45)
    stack.callback(stop)
    for _ in range(160):
        if server.poll() is not None: raise RuntimeError("temporary mysql failed")
        if "ready for connections" in (root/"log.err").read_text(): break
        time.sleep(.25)
    else: raise TimeoutError()
    init.unlink()
    (root/"history-mysql.properties").write_text(f"database={name}\nport={port}\npassword={password}\n")

with tempfile.TemporaryDirectory(prefix='gem-pix-lab-') as tmp, ExitStack() as stack:
    root=Path(tmp)
    cp=[root]
    for dep in ['com.google.code.gson/gson/2.10','org.xerial/sqlite-jdbc/3.46.0.0','org.slf4j/slf4j-api/2.0.9']:
        cp.append(next(j for j in (cache/dep).glob('*/*.jar') if 'sources' not in j.name))
    if '--mysql' in sys.argv:
        cp.append(next((cache/"com.mysql/mysql-connector-j/9.1.0").glob("*/*.jar")))
    cp=os.pathsep.join(map(str,cp))
    run("javac","-proc:none","-J-Xmx150m","-cp",cp,"-d",tmp,here/"GemPortal.java",here/"PortalTest.java",here/"Probe.java",
        lab/"Webhook.java",lab/"Orders.java",lab/"Pix.java",next((repo/"common/src/main").rglob("GemCreditRequest.java")))
    shutil.copyfile(lab/"packages.properties",root/"packages.properties")
    cert("server")
    run("openssl","pkcs12","-export","-out","server.p12","-inkey","server.key","-in","server.crt",
        "-passout","env:PIX_LAB_STORE_PASSWORD")
    people={}
    orders=sqlite3.connect(root/"orders.db")
    wallet=sqlite3.connect(root/"wallet.db")
    orders.execute("CREATE TABLE pix(created INT,id TEXT,gems INT,cents INT,state TEXT,tx TEXT,owner TEXT,payment TEXT)")
    wallet.execute("CREATE TABLE bbe_gem_operations(created_at INT,id TEXT,source TEXT,balance_before INT,balance_after INT,player_uuid TEXT,status TEXT)")
    for i,buyer in enumerate(("alice","bruno")):
        cert(buyer)
        owner,order,tx,spend=[str(uuid.uuid4()) for _ in range(4)]
        people[buyer]=(owner,order,tx,spend)
        run("keytool","-importcert","-noprompt","-storetype","PKCS12","-keystore","buyers.p12",
            "-storepass:env","PIX_LAB_STORE_PASSWORD","-alias",owner,"-file",buyer+".crt")
        amount=(50,110)[i]
        orders.execute("INSERT INTO pix VALUES(?,?,?,?,?,?,?,?)",(1800000000,order,amount,(990,1990)[i],"DONE",tx,owner,"never-show-payment"))
        wallet.execute("INSERT INTO bbe_gem_operations VALUES(?,?,?,?,?,?,?)",(1800000000000,tx,"pix_sandbox",0,amount,owner,"COMPLETED"))
        wallet.execute("INSERT INTO bbe_gem_operations VALUES(?,?,?,?,?,?,?)",(1800000000090,spend,"gemshop",amount,amount-50,owner,"COMPLETED"))
    for db in (orders,wallet): db.commit();db.close()
    before=[hashlib.sha256((root/n).read_bytes()).digest() for n in ["orders.db","wallet.db"]]
    if "--mysql" in sys.argv: mysql(root,stack)
    cert("unknown")
    p=subprocess.Popen(["java","-Xmx128m","-cp",cp,"PortalTest",tmp],env=env,cwd=root,stdin=subprocess.PIPE,stdout=subprocess.PIPE)
    try:
        private,public=map(int,p.stdout.readline().split())
        status,prices=request(public,"/precos")
        assert status==200 and all("R$ "+v in prices for v in ("9,90","19,90","39,90","79,90","149,90"))
        assert request(public,"/historico")[0]==404
        for buyer in (None,"unknown"):
            try: request(private,"/historico",buyer)
            except (ssl.SSLError,ConnectionError,http.client.RemoteDisconnected): pass
            else: raise AssertionError("unauthenticated client accepted")
        for buyer,other in (("alice","bruno"),("bruno","alice")):
            status,page=request(private,"/historico",buyer)
            assert status==200 and "Confirmado" in page and "-50" in page and "never-show-payment" not in page
            assert all(item[:12] in page for item in people[buyer][1:])
            assert not any(item[:12] in page for item in people[other])
            assert people[buyer][0] not in page
            assert request(private,"/historico?uuid="+people[other][0],buyer)[0]==404
        print("PASS HTTPS prices, mTLS two buyers, no certificate, unregistered certificate, order/credit/spend, cross-account isolation")
        if "--mysql" in sys.argv:
            shutil.copyfile(root/"buyers.p12",root/"mysql-ca.p12")
            assert request(private,"/historico","bruno")[0]==503
            print("PASS HTTPS read-only MySQL VERIFY_IDENTITY, foreign CA blocked")
            sys.exit(0)
        time.sleep(1.1)
        run("keytool","-delete","-alias",people["alice"][0],"-keystore","buyers.p12","-storepass:env","PIX_LAB_STORE_PASSWORD")
        assert request(private,"/historico","alice")[0]==403
        assert request(private,"/historico","bruno")[0]==200
        assert request(private,"/sandbox/gems/orders","bruno",{})[0]==404
        (root/"buyers.p12").rename(root/"offline")
        assert request(private,"/historico","bruno")[0]==503
        assert request(public,"/historico","bruno")[0]==404
        assert any(request(public,"/no-route")[0]==429 for _ in range(25))
        assert request(private,"/historico","alice")[0]==503
        print("PASS live revocation, missing store closed, separate limits and routes")
        time.sleep(1.1)
        ts=str(int(time.time()))
        msg=f"id:ordtest;request-id:abc;ts:{ts};"
        proof=hmac.new(env['TEST_WEBHOOK'].encode(),msg.encode(),hashlib.sha256).hexdigest()
        headers={"x-request-id":"abc","x-signature":f"ts={ts},v1={proof}"}
        endpoint="/sandbox/gems/orders?type=order&data.id=ORDTEST"
        assert request(public,endpoint,headers=headers)[0]==200
        assert request(public,endpoint,headers=headers)[0]==200
        assert request(public,endpoint+"&data.id=ORDTEST",headers=headers)[0]==400
        assert request(public,endpoint+"2",headers=headers)[0]==401
        assert request(public,endpoint,headers={})[0]==401
        assert before==[hashlib.sha256((root/n).read_bytes()).digest() for n in ["orders.db","wallet.db"]]
        print("PASS local HTTPS to audited Webhook/Orders signature check, replay, duplicate parameter, altered ID, missing signature, databases unchanged")
    finally:
        p.stdin.close()
        p.wait(timeout=10)
