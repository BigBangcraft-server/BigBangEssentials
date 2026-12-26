package com.pedrodalben.bigbangessentials.economy.gems.pix;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Set;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Only for a separately authorized TEST account. Never infer environment from token prefix.
 * No config lookup, automatic startup, redirects, logging or retry on ambiguous failures.
 */
final class SandboxOrdersHttp implements Orders.Transport {
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    private final String testToken;

    SandboxOrdersHttp(String explicitlyAuthorizedTestToken) {
        if (explicitlyAuthorizedTestToken==null || explicitlyAuthorizedTestToken.isBlank())
            throw new IllegalArgumentException();
        testToken=explicitlyAuthorizedTestToken;
    }

    public JsonObject call(String method,String path,String key,JsonObject body) throws Exception {
        boolean read=method.equals("GET") && (path.equals("/users/me") || path.matches("/v1/orders/ORD[a-zA-Z0-9]{1,64}"));
        boolean write=method.equals("POST") && key!=null && key.matches("[a-f0-9-]{36}")
            && ((path.equals("/v1/orders") && body!=null) ||
                (path.matches("/v1/orders/ORD[a-zA-Z0-9]{1,64}/cancel") && body==null));
        if (!read && !write) throw new IllegalArgumentException();
        var builder=HttpRequest.newBuilder(URI.create("https://api.mercadopago.com"+path))
            .timeout(Duration.ofSeconds(10)).header("Authorization","Bearer "+testToken)
            .header("Accept","application/json");
        if (write) builder.header("X-Idempotency-Key",key).header("Content-Type","application/json")
            .POST(body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body.toString()));
        var response=http.send(builder.build(),HttpResponse.BodyHandlers.ofByteArray());
        if (!Set.of(200,201,204).contains(response.statusCode()) || response.body().length>262144)
            throw new IOException("Orders HTTP "+response.statusCode());
        if (path.endsWith("/cancel")) return new JsonObject();
        try { return JsonParser.parseString(new String(response.body(),UTF_8)).getAsJsonObject(); }
        catch (RuntimeException invalid) { throw new IOException("Orders JSON"); }
    }
}
