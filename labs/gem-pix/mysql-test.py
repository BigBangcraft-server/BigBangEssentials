"""Run the opt-in tests against a new MySQL datadir on loopback only."""
import json, os, secrets, socket, subprocess, tempfile, time
from pathlib import Path

os.umask(0o077)
if "PIX_LAB_EXPECT_CALLBACK" in os.environ:
    if os.environ["PIX_LAB_EXPECT_CALLBACK"] != "orders" or not os.environ.get("PIX_LAB_SANDBOX_ENV"):
        raise SystemExit("Orders callback needs an explicit sandbox config")
    config_path = Path(os.environ["PIX_LAB_SANDBOX_ENV"])
    if not config_path.is_absolute() or not config_path.is_file() or config_path.stat().st_mode & 0o077:
        raise SystemExit("Use a private absolute sandbox file")
    keys = [line.split("=",1)[0] for line in config_path.read_text().splitlines() if line.strip()]
    expected = ["MERCADO_PAGO_SANDBOX_"+k for k in ("ACCESS_TOKEN","COLLECTOR_ID","WEBHOOK_SECRET")]
    if sorted(keys) != sorted(expected):
        raise SystemExit("Use exactly three dedicated sandbox entries")

with tempfile.TemporaryDirectory(prefix="gem-pix-lab-") as temp:
    root = Path(temp)
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    password = secrets.token_hex(24)
    name = "pix_lab_" + secrets.token_hex(6)
    init = root / "setup.sql"
    init.write_text(f"""ALTER USER 'root'@'localhost' IDENTIFIED BY '{secrets.token_hex(24)}';
CREATE DATABASE {name};
CREATE USER 'pixlab'@'127.0.0.1' IDENTIFIED WITH mysql_native_password BY '{password}';
GRANT SHUTDOWN ON *.* TO 'pixlab'@'127.0.0.1';
GRANT ALL ON {name}.* TO 'pixlab'@'127.0.0.1';
""")
    base = ["/usr/sbin/mysqld", "--no-defaults", "--datadir="+temp+"/db", "--log-error="+temp+"/log.err",
            "--skip-log-bin", "--innodb-buffer-pool-size=32M","--performance-schema=OFF","--mysqlx=OFF",
            "--secure-file-priv=NULL","--max-connections=24","--tmpdir="+temp]
    subprocess.run(base+["--initialize-insecure"],check=True,timeout=60)
    server = subprocess.Popen(base+["--bind-address=127.0.0.1","--skip-name-resolve","--port="+str(port),
        "--socket="+temp+"/mysql.sock","--pid-file="+temp+"/mysql.pid","--init-file="+str(init)])
    try:
        for _ in range(160):
            if server.poll() is not None: raise RuntimeError("temporary mysqld failed")
            if "ready for connections" in (root/"log.err").read_text(): break
            time.sleep(0.25)
        else: raise TimeoutError()
        init.unlink()
        config=root/"database.json"
        config.write_text(json.dumps(dict(enabled=True,required=True,type="MYSQL",
            mysql=dict(host="127.0.0.1",port=port,database=name,username="pixlab",password=password))))
        # Reuse the disposable DB only. The EasyVIP suite excludes the standalone Pix module.
        easyvip=os.environ.get("EASYVIP_TEST_ROOT")
        profile="-PeasyVipFixture="+str(Path(easyvip).resolve()) if easyvip else "-PgemPixLab=true"
        suite="*EasyVipWalletTest" if easyvip else "*GemPix*Test"
        cmd = ["./gradlew","--offline","--no-daemon","--no-configuration-cache","--no-parallel","--max-workers=2",
            profile,"-PftbMods="+str(Path.home()/"Documentos/ChatGPT/bigbangcraft/cobblemon/servidor-teste/mods"),
            ":common:test","--tests",suite,"--tests","*StoreOffersTest","--tests","*GemShopTest",":fabric:remapJar"]
        subprocess.run(cmd,cwd=Path(__file__).resolve().parents[2],env=dict(os.environ,PIX_LAB_CONFIG=str(config)),check=True)
    finally:
        if server.poll() is None:
            client=root/"private.cnf"
            client.write_text(f"[client]\nuser=pixlab\npassword={password}\n")
            subprocess.run(["mysqladmin","--defaults-file="+str(client),"--protocol=tcp","--host=127.0.0.1",
                "--port="+str(port),"shutdown"],check=True,timeout=30)
        server.wait(timeout=45)
