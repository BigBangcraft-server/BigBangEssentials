# BigBangEssentials ↔ Asas · v1
Fabric dedicado 1.21.1, mod id `bigbangessentials`, Java 21. Dependência opcional. Contrato estático público de leitura, só tipos JDK, sem pacote compartilhado para copiar.

```java
// com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi
public static int version(); // 1
public static boolean ownsWing(java.util.UUID player, String wingId);
public static java.util.Set<String> wings(java.util.UUID player);
```

Consultar na thread do servidor após SERVER_STARTED, ao abrir /asas e ao equipar. Leitura de direitos persistentes vitalícios, sem durabilidade. Não consultar a cada tick. Mod ausente, versão desconhecida, erro ou indisponibilidade devem bloquear apenas skins pagas. Sem dependência de compilação, conferir isModLoaded("bigbangessentials") e usar Class.forName("com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi").getMethod("ownsWing", UUID.class, String.class).invoke(null, uuid, id). Não manter cache entre telas.

IDs permanentes `wing_01` a `wing_15`, inclusive, sem tradução. Usar UUID do GameProfile recebido pelo servidor após autenticação, nunca derivar de nick. BigBangEssentials é a única fonte dessas concessões. Débito e direito na mesma transação. /gemas asas abre a vitrine e /gemas abre a carteira. Esperamos /asas para coleção como comando do jogador, sem elevação. A sessão de asas controla seleção e renderização. Nenhuma gravação cruzada ou entrega via comando.

Preço inicial configurável de 50 gemas por skin. Direito estritamente visual. Proposta para homologação: visual básico gratuito fora desses IDs e voo com mesmas condições, limites e bloqueios para qualquer jogador elegível, sem consultar compra, saldo ou VIP. Validar com Pedro antes de ativar. Mudanças incompatíveis exigirão nova versão.
