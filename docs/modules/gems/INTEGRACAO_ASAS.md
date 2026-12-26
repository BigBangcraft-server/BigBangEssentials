# BigBangEssentials ↔ Asas · v1
Fabric dedicado 1.21.1, mod id `bigbangessentials`, Java 21. Dependência opcional. Contrato estático público de leitura, só tipos JDK, sem pacote compartilhado para copiar.

```java
// com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi
public static int version(); // 1
public static boolean salesEnabled(); // opt-in desde o build 1625
public static boolean ownsWing(java.util.UUID player, String wingId);
public static java.util.Set<String> wings(java.util.UUID player);
public static java.util.concurrent.CompletableFuture<java.util.Set<String>> wingsAsync(java.util.UUID player);
```

Consultar após SERVER_STARTED, ao abrir /asas e ao equipar. Preferir wingsAsync e aplicar o resultado na thread do servidor após revalidar sessão e UUID. As consultas síncronas podem esperar o banco. Não usar join no tick. Leitura de direitos persistentes vitalícios, sem durabilidade. Não consultar a cada tick. Mod ausente, versão desconhecida, erro ou indisponibilidade devem bloquear apenas skins pagas. Sem dependência de compilação, conferir isModLoaded("bigbangessentials") e usar Class.forName("com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi").getMethod("ownsWing", UUID.class, String.class).invoke(null, uuid, id). Não manter cache entre telas.

IDs permanentes `wing_01` a `wing_15`, inclusive, sem tradução. Usar UUID do GameProfile recebido pelo servidor após autenticação, nunca derivar de nick. BigBangEssentials é a única fonte dessas concessões. Débito e direito na mesma transação. /gemas asas abre a vitrine e /gemas abre a carteira. Esperamos /asas para coleção como comando do jogador, sem elevação. A sessão de asas controla seleção e renderização. Nenhuma gravação cruzada ou entrega via comando.

## Vitrine fechada por padrão

No build 1625 a abertura da loja exige uma decisão do servidor. Sem a propriedade JVM `bigbangessentials.gems.sales` explicitamente verdadeira, a vitrine não abre e a carteira recusa o débito de origem `gemshop` e créditos de origem `webstore`. A leitura de direitos, o histórico textual e o saldo não dependem dessa autorização. Os testes controlam a propriedade apenas em processos e carteiras descartáveis. Não há pagamento, catálogo externo ou transporte de pedidos nesta integração.

A configuração da sidebar é independente de vendas. Para o BigMonCraft o modelo C usa `{missions}` após o saldo e omite o subtítulo. A negociação do cliente 0.8.17+porto.3 evita a sobreposição de estatísticas. A região do spawn usa o módulo de servidor com `nativeCollision` ligado e o identificador administrativo configurado no mundo. Mantenha dados operacionais fora do repositório.

## Compatibilidade da compra no Fabric

O Addons do cliente registra o receptor S2C `bigminecraftaddons:wings/state_v1`. Com o Addons presente no servidor, o Essentials consulta `ServerPlayNetworking.canSend(player, channel)` na conexão em uso. Esse é o mesmo canal de estado usado pela coleção. A consulta indica compatibilidade declarada, sem provar que o cliente renderizou o modelo. Não usar número da versão, permissões ou saldo como sinal de compatibilidade.

A vitrine exclusiva de asas e o atalho `/gemas asas` exigem o canal. Nas categorias mistas, bloquear individualmente as ofertas de `wing_01` até `wing_15`. Revalidar ao abrir a confirmação, ao clicar em confirmar e, após reler catálogo e direitos, na thread do servidor antes de iniciar o débito. Verificar a mesma sessão, tela e permissão. Sem suporte, orientar atualização e reconexão. Não reservar, debitar ou criar direito. A perda do canal após autorização não cancela uma transação já iniciada. O recibo confirmado permanece válido em toda reconexão, inclusive se o jogador trocar de cliente.

O Addons continua responsável por conferir o canal e o direito ao equipar. A API de leitura v1 e a chave de compra permanecem independentes da conexão. Se o protocolo mudar, coordenar a migração do identificador nos dois mods antes de atualizar o servidor.

## Aparência e voo

O catálogo padrão contém 15 asas de 50 gemas. O recibo de compra é permanente. O identificador antigo `basic` continua reservado na ordem de rede e deixou de ser equipável. O servidor restaura somente seleções com recibo. OP não concede direito no menu.

O Addons exige uma asa adquirida e equipada e a regra `bigWingFlight` para a planagem virtual em Survival. Preserva as restrições de combate, áreas e dimensões, usa o foguete vanilla e deixa o slot de peito intacto. A regra começa desligada. Antes de qualquer venda por dinheiro real, revisar a regra oficial de vantagens competitivas e a disponibilidade de uma rota equivalente sem pagamento.

A JVM aceita `-Dbigbangessentials.gems.shop=true` para gastar saldo existente dentro do jogo. Deixar `bigbangessentials.gems.sales` desligado para vedar crédito da origem webstore. A propriedade comercial anterior continua habilitando ambos os caminhos para instalações que já optaram por ela.
