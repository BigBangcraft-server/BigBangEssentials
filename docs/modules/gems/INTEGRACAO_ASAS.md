# BigBangEssentials ↔ Asas · v1
Fabric dedicado 1.21.1, mod id `bigbangessentials`, Java 21. Dependência opcional. Contrato estático público de leitura, só tipos JDK, sem pacote compartilhado para copiar.

```java
// com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi
public static int version(); // 1
public static boolean ownsWing(java.util.UUID player, String wingId);
public static java.util.Set<String> wings(java.util.UUID player);
public static java.util.concurrent.CompletableFuture<java.util.Set<String>> wingsAsync(java.util.UUID player);
```

Consultar após SERVER_STARTED, ao abrir /asas e ao equipar. Preferir wingsAsync e aplicar o resultado na thread do servidor após revalidar sessão e UUID. As consultas síncronas podem esperar o banco. Não usar join no tick. Leitura de direitos persistentes vitalícios, sem durabilidade. Não consultar a cada tick. Mod ausente, versão desconhecida, erro ou indisponibilidade devem bloquear apenas skins pagas. Sem dependência de compilação, conferir isModLoaded("bigbangessentials") e usar Class.forName("com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi").getMethod("ownsWing", UUID.class, String.class).invoke(null, uuid, id). Não manter cache entre telas.

IDs permanentes `wing_01` a `wing_15`, inclusive, sem tradução. Usar UUID do GameProfile recebido pelo servidor após autenticação, nunca derivar de nick. BigBangEssentials é a única fonte dessas concessões. Débito e direito na mesma transação. /gemas asas abre a vitrine e /gemas abre a carteira. Esperamos /asas para coleção como comando do jogador, sem elevação. A sessão de asas controla seleção e renderização. Nenhuma gravação cruzada ou entrega via comando.

Preço inicial configurável de 50 gemas por skin. A propriedade vitalícia cobre exclusivamente a aparência. O Addons define a Andorinha (`basic`) gratuita fora desses 15 IDs. O comando /gamerule bigWingFlight permanece desligado por padrão. Quando autorizado para avaliação, o mesmo avanço de fundir ferro, as mesmas restrições e o mesmo uso de foguetes valem para todas as aparências, inclusive a gratuita. Pagamento, saldo ou VIP não desbloqueiam nem aceleram a progressão de voo. Validar equilíbrio e regras antes de qualquer ativação. Mudanças incompatíveis exigirão nova versão.
