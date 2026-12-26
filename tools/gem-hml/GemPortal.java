import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Isolated lab sidecar. No Minecraft, payment creation or shared authentication services. */
public final class GemPortal implements AutoCloseable {
    static final String CALLBACK="/sandbox/gems/orders";
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(ZoneId.of("America/Sao_Paulo"));
    private final Path root;
    private final HttpsServer history, notices;
    private static final class Lane {
        private long second;
        private int requests;
        private final ExecutorService pool=new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32),new ThreadPoolExecutor.AbortPolicy());
        synchronized boolean limited(){
            long now=System.nanoTime()/1_000_000_000;
            if(now!=second){second=now; requests=0;}
            return ++requests>12;
        }
    }
    private final Lane receipts=new Lane(), callbacks=new Lane();
    private final char[] storePassword;
    private final Map<X509Certificate,UUID> accounts=new HashMap<>();
    private final HttpClient local=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
        .followRedirects(HttpClient.Redirect.NEVER).proxy(HttpClient.Builder.NO_PROXY).build();
    private final int upstream;
    private final String prices;

    private static KeyStore store(Path file,char[] password) throws Exception {
        KeyStore ks=KeyStore.getInstance("PKCS12");
        try(var in=Files.newInputStream(file)){ ks.load(in,password); }
        return ks;
    }

    GemPortal(Path directory,char[] password,int historyPort,int notificationPort,int upstream) throws Exception {
        root=directory.toRealPath();
        if(!root.getFileName().toString().startsWith("gem-pix-lab-") || upstream<1024 || upstream>65535)
            throw new IllegalArgumentException("sandbox only");
        if((historyPort!=0 && historyPort==notificationPort) || historyPort==upstream || notificationPort==upstream)
            throw new IllegalArgumentException("ports must be separate");
        this.upstream=upstream;
        storePassword=password.clone();
        prices=prices(root.resolve("packages.properties"));
        var keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(store(root.resolve("server.p12"),password),password);
        var buyers=store(root.resolve("buyers.p12"),password);
        for(String alias:Collections.list(buyers.aliases())) {
            if(!buyers.isCertificateEntry(alias)) throw new IllegalArgumentException();
            var cert=(X509Certificate)buyers.getCertificate(alias);
            UUID owner=UUID.fromString(alias);
            if(!owner.toString().equals(alias) || cert.getBasicConstraints()!=-1 ||
                accounts.putIfAbsent(cert,owner)!=null) throw new IllegalArgumentException();
        }
        if(accounts.isEmpty()) throw new IllegalArgumentException();
        var trust=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(buyers);
        history=listener(historyPort,keys,trust);
        try { notices=listener(notificationPort,keys,null); }
        catch(Exception e){ history.stop(0); throw e; }
        history.start();
        notices.start();
    }

    private HttpsServer listener(int port,KeyManagerFactory keys,TrustManagerFactory trust) throws Exception {
        SSLContext tls=SSLContext.getInstance("TLS");
        tls.init(keys.getKeyManagers(),trust==null?null:trust.getTrustManagers(),null);
        var server=HttpsServer.create(new InetSocketAddress("127.0.0.1",port),16);
        server.setHttpsConfigurator(new HttpsConfigurator(tls) {
            @Override public void configure(HttpsParameters params) {
                var settings=tls.getDefaultSSLParameters();
                settings.setProtocols(new String[]{"TLSv1.3","TLSv1.2"});
                settings.setNeedClientAuth(trust!=null);
                params.setSSLParameters(settings);
            }
        });
        server.setExecutor((trust!=null?receipts:callbacks).pool);
        server.createContext("/",exchange->serve((HttpsExchange)exchange,trust!=null));
        return server;
    }

    // A cached TLS session must never extend a deleted binding.
    private boolean registered(UUID owner,X509Certificate peer) throws Exception {
        var current=store(root.resolve("buyers.p12"),storePassword);
        return current.isCertificateEntry(owner.toString()) && peer.equals(current.getCertificate(owner.toString()));
    }

    private void serve(HttpsExchange ex,boolean privatePort) throws IOException {
        try(ex){
            int status=404;
            String body="";
            try {
                var uri=ex.getRequestURI();
                if(uri.isAbsolute() || uri.getRawAuthority()!=null || uri.getRawFragment()!=null) status=400;
                else if((privatePort?receipts:callbacks).limited()) status=429;
                else if(privatePort && "/historico".equals(uri.toString()) && "GET".equals(ex.getRequestMethod())){
                    var peer=(X509Certificate)ex.getSSLSession().getPeerCertificates()[0];
                    peer.checkValidity();
                    var owner=accounts.get(peer);
                    if(owner==null || !registered(owner,peer)) status=403;
                    else { body=page("Meus recibos",history(owner)); status=200; }
                } else if(!privatePort && "/precos".equals(uri.toString()) && "GET".equals(ex.getRequestMethod())){
                    body=page("Pacotes de gemas",prices); status=200;
                } else if(!privatePort && CALLBACK.equals(uri.getRawPath()) && "POST".equals(ex.getRequestMethod())){
                    status=forward(ex);
                }
            } catch(Exception unavailable){status=503;body="";}
            var h=ex.getResponseHeaders();
            h.set("Content-Type","text/html; charset=utf-8");
            h.set("Cache-Control","private, no-store");
            h.set("X-Content-Type-Options","nosniff");
            h.set("Referrer-Policy","no-referrer");
            h.set("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'");
            byte[] bytes=body.getBytes(UTF_8);
            ex.sendResponseHeaders(status,bytes.length==0?-1:bytes.length);
            if(bytes.length>0) ex.getResponseBody().write(bytes);
        }
    }

    private int forward(HttpsExchange ex) throws Exception {
        var raw=ex.getRequestURI().getRawQuery();
        if(raw==null || !raw.matches("[a-zA-Z0-9.=&]{1,256}")) return 400;
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+upstream+CALLBACK+"?"+raw))
            .timeout(Duration.ofSeconds(14));
        for(String name:List.of("x-request-id","x-signature")){
            var values=ex.getRequestHeaders().get(name);
            if(values==null || values.size()!=1 || values.getFirst().length()>128) return 401;
            req.header(name,values.getFirst());
        }
        if(ex.getRequestBody().readNBytes(16385).length>16384) return 413;
        // The audited handler verifies the original signed fields and fetches the provider order.
        return local.send(req.POST(HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private Connection sqlite(String file) throws Exception {
        Path path=root.resolve(file);
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException();
        var c=DriverManager.getConnection("jdbc:sqlite:"+path.toUri()+"?mode=ro");
        try(var s=c.createStatement()){s.execute("PRAGMA query_only=ON");}
        return c;
    }

    private Connection wallet() throws Exception {
        Path file=root.resolve("history-mysql.properties");
        if(Files.notExists(file)) return sqlite("wallet.db");
        var cfg=new Properties();
        try(var in=Files.newBufferedReader(file)){cfg.load(in);}
        String schema=cfg.getProperty("database");
        int port=Integer.parseInt(cfg.getProperty("port"));
        if(!schema.matches("pix_lab_[a-f0-9]{12}") || port<1024 || port==3306 || port>65535) throw new IOException();
        var jdbc=new Properties();
        jdbc.setProperty("user","pixhistory");
        jdbc.setProperty("password",cfg.getProperty("password"));
        jdbc.setProperty("trustCertificateKeyStoreUrl",root.resolve("mysql-ca.p12").toUri().toString());
        jdbc.setProperty("trustCertificateKeyStoreType","PKCS12");
        jdbc.setProperty("trustCertificateKeyStorePassword",new String(storePassword));
        jdbc.setProperty("fallbackToSystemTrustStore","false");
        var c=DriverManager.getConnection("jdbc:mysql://127.0.0.1:"+port+"/"+schema+
            "?connectTimeout=2000&socketTimeout=4000&sslMode=VERIFY_IDENTITY",jdbc);
        c.setReadOnly(true);
        return c;
    }

    private static String receipt(String value){
        return value==null?"—":"#"+UUID.fromString(value).toString().substring(0,12);
    }
    private static String price(int cents){
        return String.format(Locale.ROOT,"R$ %d,%02d",cents/100,cents%100);
    }
    private static String prices(Path file) throws Exception {
        Properties cfg=new Properties();
        try(var in=Files.newBufferedReader(file)){cfg.load(in);}
        if(!"false".equals(cfg.getProperty("enabled")) || !"false".equals(cfg.getProperty("approved")) || cfg.size()!=7)
            throw new IOException();
        StringBuilder html=new StringBuilder("<table><tr><th>Gemas<th>Preço");
        int gems=0,cents=0;
        for(int i=1;i<=5;i++){
            var line=cfg.getProperty("p"+i,"");
            if(!line.matches("[1-9][0-9]{0,6},[1-9][0-9]{0,6}")) throw new IOException();
            var pair=line.split(",");
            int qty=Integer.parseInt(pair[0]),amount=Integer.parseInt(pair[1]);
            if(amount<=cents || (i>1 && (long)amount*gems>=(long)cents*qty)) throw new IOException();
            html.append("<tr><td>").append(qty).append("<td>").append(price(amount));
            gems=qty;cents=amount;
        }
        return html.append("</table><p>Simulação sem cobrança. Confira o preço final dentro do jogo.</p>").toString();
    }

    private String history(UUID owner) throws Exception {
        StringBuilder h=new StringBuilder("<h2>Pedidos Pix</h2><table><tr><th>Data<th>Pedido<th>Pacote<th>Pagamento<th>Crédito");
        try(var db=sqlite("orders.db");var s=db.prepareStatement(
            "SELECT created,id,gems,cents,state,tx FROM pix WHERE owner=? ORDER BY created DESC,rowid DESC LIMIT 50")){
            s.setString(1,owner.toString());
            try(var r=s.executeQuery()){
                while(r.next()){
                    String status=switch(r.getString(5)){
                        case "DONE" -> "Confirmado";
                        case "CREDITING" -> "Crédito em processamento";
                        case "CLOSED" -> "Encerrado";
                        case "EXPIRED" -> "Expirado";
                        case "PENDING" -> "Aguardando Pix";
                        case "PROCESSING","NEW","BOUND" -> "Processando";
                        default -> "Em análise";
                    };
                    h.append("<tr><td>").append(DATE.format(Instant.ofEpochSecond(r.getLong(1))))
                        .append("<td>").append(receipt(r.getString(2))).append("<td>").append(r.getInt(3))
                        .append(" gemas · ").append(price(r.getInt(4))).append("<td>").append(status)
                        .append("<td>").append(receipt(r.getString(6)));
                }
            }
        }
        h.append("</table><h2>Créditos e gastos</h2><table><tr><th>Data<th>Recibo<th>Origem<th>Gemas<th>Saldo");
        try(var db=wallet();var s=db.prepareStatement(
            "SELECT created_at,id,source,balance_after-balance_before,balance_after FROM bbe_gem_operations "+
            "WHERE player_uuid=? AND status='COMPLETED' AND balance_before<>balance_after ORDER BY created_at DESC,id DESC LIMIT 50")){
            s.setString(1,owner.toString());
            try(var r=s.executeQuery()){
                while(r.next()){
                    String from=switch(r.getString(3)){
                        case "gemshop" -> "Loja";
                        case "pix_sandbox" -> "Pix de teste";
                        case "event" -> "Evento";
                        default -> "Carteira";
                    };
                    h.append("<tr><td>").append(DATE.format(Instant.ofEpochMilli(r.getLong(1))))
                        .append("<td>").append(receipt(r.getString(2))).append("<td>").append(from)
                        .append("<td>").append(r.getLong(4)>0?"+":"").append(r.getLong(4))
                        .append("<td>").append(r.getLong(5));
                }
            }
        }
        return h.append("</table><p>Até 50 registros por seção · Horário de Brasília</p>").toString();
    }

    private static String page(String title,String content){
        return """
            <!doctype html><html lang="pt-BR"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{max-width:54rem;margin:auto;padding:1.3rem;background:#0d1929;color:#edf6ff;font:1rem/1.5 system-ui}
            b{color:#6ee4be}table{display:block;overflow-x:auto;border-collapse:collapse}
            th,td{padding:.75rem;text-align:left;white-space:nowrap;border-bottom:1px solid #34465b}
            th{background:#203349}p{color:#c2d6e9}</style>
            """+"<title>"+title+"</title><b>BigMonCraft · Homologação</b><h1>"+title+"</h1>"+content+"</html>";
    }

    int historyPort(){return history.getAddress().getPort();}
    int notificationPort(){return notices.getAddress().getPort();}
    @Override public void close(){history.stop(0); notices.stop(0); receipts.pool.shutdownNow();callbacks.pool.shutdownNow();local.close(); Arrays.fill(storePassword,(char)0);}

    public static void main(String[] args) throws Exception {
        System.setProperty("sun.net.httpserver.maxReqTime","7");
        System.setProperty("sun.net.httpserver.maxRspTime","18");
        System.setProperty("sun.net.httpserver.maxReqHeaders","32");
        System.setProperty("jdk.httpserver.maxConnections","48");
        var service=new GemPortal(Path.of(System.getenv("PIX_LAB_DIR")),System.getenv("PIX_LAB_STORE_PASSWORD").toCharArray(),
            Integer.parseInt(System.getenv("PIX_LAB_HISTORY_TLS_PORT")),Integer.parseInt(System.getenv("PIX_LAB_ORDERS_TLS_PORT")),
            Integer.parseInt(System.getenv("PIX_LAB_WEBHOOK_PORT")));
        Runtime.getRuntime().addShutdownHook(new Thread(service::close));
    }
}
