# Gemas do BigMonCraft

Em desenvolvimento local. BigBangEssentials comum com entrada Fabric 1.21.1, Java 21. O mod base BigMonCraft continua cuidando de suas integrações de mapa. O cliente recebe um baú vanilla de seis linhas. Aparência e seleção no Addons têm um [contrato separado](INTEGRACAO_ASAS.md). Não instalar nem anunciar esta versão de laboratório.

**Loja fechada por padrão no 1625.** Ver [controle de abertura e direitos](INTEGRACAO_ASAS.md). As entradas de vitrine abaixo descrevem o ambiente de homologação com a abertura explícita.

## Uso e permissões

| Entrada | Ação | LuckPerms |
| --- | --- | --- |
| /gemas | Saldo disponível, reservas no diamante, loja e coleção | bigbangessentials.gems.balance |
| /gemas asas | Vitrine de asas, exige o canal do Addons na conexão | bigbangessentials.gems.balance |
| Histórico na carteira | Movimentações do próprio UUID | balance mais bigbangessentials.gems.history |
| /gemas saldo, /gems | Consulta textual | regras existentes |
| /gemas top, /gemas shop, /cash | Ranking e AdminShop anteriores | regras existentes |
| /asas | Abrir coleção com a identidade do jogador | responsabilidade do Addons |

O menu usa PermissionAPI, inclusive no clique, e não altera grupos. Nenhuma nova permissão administrativa. Reservar `bigbangessentials.gems.admin.give` ao operador autorizado quando precisar de concessão manual, com motivo. Não usar esse comando para entregas automáticas, pois ele gera uma chave nova. Não conceder curingas aos jogadores. Revisar produtos e transferências de toda a economia existente, inclusive AdminShop e outros servidores que possam compartilhar o banco, antes de permitir gemas compradas.

## Catálogo

A primeira abertura gera `world/serverconfig/bigbangessentials/gem_shop.json`. A vitrine inicial contém wing_01 a wing_15 por 50 gemas cada. Os nomes seguem a tabela do Addons em d31f8d7, de Monarca Solar a Lua Crescente. A loja usa itens registrados como ícones. A coleção usa as miniaturas 3D do Addons. Configurações locais anteriores permanecem intactas e precisam de revisão manual. A configuração tem listas `categories` e `products`. Exemplo mínimo de formato para um ambiente de teste vazio

```json
{
  "categories": [{"id":"asas","name":"Asas","icon":"minecraft:elytra","description":"Visuais permanentes"}],
  "products": [{"id":"wing_01","category":"asas","name":"Monarca Solar","icon":"minecraft:honeycomb","description":"Skin vitalícia","price":50}]
}
```

Usar até 21 categorias com 1 a 21 produtos cada, IDs únicos e estáveis, ícones registrados e preços inteiros positivos. Editar uma cópia e substituir atomicamente. O servidor relê o catálogo na abertura e na confirmação. Uma oferta alterada exige revisão e um arquivo inválido bloqueia a compra sem sobrescrever o arquivo. Remover uma oferta preserva o direito. Nunca reciclar IDs. O tipo disponível é direito vitalício. Não inserir chaves, itens consumíveis ou comandos como produtos permanentes. Um tipo futuro exigirá fluxo próprio com reserva, confirmação da entrega e liberação ou compensação.

## Livro razão e integração

A economia original continua responsável por saldos, reservas, limites e auditoria. A API de reserva, captura e liberação descrita em [gems-api.md](../../integrations/gems-api.md) continua disponível para integrações externas que precisam de uma reserva. Aqui não há estado intermediário entre captura e entrega, nem reserva a expirar. Cada confirmação gera uma referência distinta em external_reference. Uma única chave de titularidade por UUID e produto arbitra a corrida. Uma repetição da referência vencedora devolve o recibo anterior, outra referência encontra conflito e a interface confirma a propriedade. O JSON reconcilia a auditoria pendente após reiniciar. A compra chama `GemShop.purchase` com o UUID da sessão e a oferta resolvida pelo servidor. Uma operação DEBIT positiva concluída com chave `bbe:owned:v1:<uuid>:<id>` é o próprio direito vitalício. SQL mantém saldo e registro único na transação da conta. Uma tentativa recusada ganha outra referência para permitir comprar após recarga. Em MySQL, o bloqueio de leitura do recibo evita consultar uma versão anterior à espera pelo bloqueio da conta. O backend JSON legado persiste saldo e chave no mesmo estado, com auditoria pendente recuperável. Preservar as operações e chaves idempotentes nos backups e migrações. Não excluir histórico de direitos. Isolar o banco por servidor.

`GemsApi.entitlements(UUID)` devolve o conjunto imutável de produtos permanentes. Consultar fora do executor SQL, pois a interface síncrona aguarda o banco. Não consultar por tick. A carteira usa trabalho assíncrono e só modifica telas na thread do servidor se a sessão e a janela ainda corresponderem. Fechar ou desconectar após confirmar não desfaz uma compra efetivada.

Para uma premiação, o módulo confiável do evento deve validar vencedor e regra no servidor e usar `com.pedrodalben.bigbangessentials.economy.gems.shop.GemShop.awardEventAsync(uuid, quantidade, idPremio)`. O identificador global estável representa uma única premiação, por exemplo `torneio:2026-12:final:ouro`. Persistir antes da chamada e reutilizar nas novas tentativas. Conflito de UUID ou quantidade requer investigação. Sem comando público de emissão ou valor enviado pelo cliente.

## Site em sandbox

A base Rails inspecionada foi pix-store no commit 5eb17ec. ConfirmOrderPayment verifica aprovação, reconciliação e vínculo, e FulfillmentCreationService cria linhas unitárias de pedidos pagos a partir de snapshots. EasyVip valida a origem e o lease, mas seu worker atual trata chaves ou VIP. Não usar comando de console, chave fictícia de VIP nem o endpoint de conclusão de chaves para gemas.

[Patch separado](store-sandbox.patch) sem rota ou alteração de deploy. O serviço Ruby só permite ambiente de teste, servidor de desenvolvimento bigmoncraft-sandbox, pedido pago, pagamento reconciliado e linha ativa compatível com o snapshot. Executar em cópia isolada da loja

```sh
git apply --check /caminho/store-sandbox.patch
git apply /caminho/store-sandbox.patch
ruby script/gems_sandbox_smoke.rb
```

A saída da simulação é o fixture `common/src/test/resources/gems/sandbox-line.json`. O adaptador Java `GemDelivery` só recebe a referência de uma linha de um worker confiável, que precisa validar autenticação e lease antes de chamar o adaptador. Nenhum SKU mapeado por padrão. O valor de teste vive apenas na suíte. Uma linha tem uma chave permanente, inclusive em nova tentativa após perda da resposta. O crédito confirmado é o recibo durável. O ACK grava o ID da transação no item. Timeout exige consultar de novo a mesma linha, com nova concessão de processamento quando necessário. Não lançar estorno automático em resultado incerto. Manter inconsistências em revisão para conciliar pelo recibo original, inclusive antes de autorizar reembolso.

A simulação local não liga a rede, processadora, worker ou conta real. Ainda faltam homologação do transporte autenticado ponta a ponta, credenciais de teste do provedor, regras de estorno, compensação de pagamentos, retentativas operacionais e aprovação dos pacotes. Manter a emissão comercial desligada. Não há preço em reais, oferta ou produto comercial.

## Monetização e voo

Conferência em 24/12/2026 nas [Minecraft Usage Guidelines, seção Servers and Hosting](https://www.minecraft.net/en-us/usage-guidelines#servers-and-hosting). Não vender privilégios que deem vantagem competitiva ou prejudiquem a experiência. Cosméticos não podem funcionar visualmente como capas. Revisar cada modelo de asas antes de liberar. A moeda deve ficar restrita ao servidor, sem resgate, transferência para outro servidor, conversão em dinheiro, confusão com Minecoins ou afiliação com Mojang. Garantir conteúdo adequado para todas as idades, privacidade, informação de conteúdo e preços antes da entrada ou cadastro e histórico online de pagamentos e compras reais. O extrato de gemas não substitui esse histórico. Suspender chaves de caixas aleatórias até revisão do risco de jogo de azar e das regras aplicáveis.

### Escopo da carteira

A tabela bbe_gem_accounts tem chave por UUID e não contém escopo de servidor. Isolar a base e as credenciais do BigMonCraft antes de qualquer venda. Não usar schema comum a outros servidores. A árvore GemsCommand não oferece transferência entre jogadores, resgate ou câmbio. Isso não garante isolamento de integrações externas. RankupPromotionService pode debitar gemas para progressão. AdminShopTransactionService permite compra e venda conforme configuração. Antes de monetizar, verificar se há progressão competitiva, itens revendíveis, conversões indiretas, transferências ou recompensas aleatórias nesses caminhos e em outros consumidores. Não liberar pagamentos enquanto existirem riscos. O código não altera o estado ou as regras da rede.

O Addons não concede a antiga Andorinha. O recibo permite equipar o modelo correspondente. A regra de planagem `bigWingFlight` começa desligada e o servidor exige uma asa adquirida e ativa junto das condições de Survival, movimento e atividade. Para gastar só as gemas já obtidas em jogo, ligar `bigbangessentials.gems.shop` e manter `bigbangessentials.gems.sales` desligado. Não acionar VipFlight, /fly ou alterar permissões de voo pela compra.

## Validação e rollback

Rodar em cópia descartável porque o Gradle incrementa o build e as suítes antigas usam caminhos relativos. Usar Java 21 e dependências do projeto. Para testar o cliente offline local com dados sintéticos e rede isolada

```sh
bash gradlew --offline --no-daemon --no-configuration-cache :common:test --tests '*.economy.gems.*' --tests '*.api.BigBangEssentialsGemsApiTest' :fabric:remapJar
~/.local/bin/codex-minecraft --leve -- unshare -Urn python3 -B tools/bigmoncraft/ensaio_gemas_local.py CAMINHO_DO_JAR NOVA_PASTA_DE_EVIDENCIAS
~/.local/bin/codex-minecraft -- unshare -Urn python3 -B tools/bigmoncraft/ensaio_gemas_local.py CAMINHO_DO_JAR OUTRA_PASTA_DE_EVIDENCIAS ADDONS_ATUAL ADDONS_SEM_ASAS
```

O modo leve verifica o bloqueio sem Addons e cria uma categoria mista apenas no mundo descartável. Confere que um produto genérico segue disponível enquanto o visual de asa está bloqueado. No ensaio completo, passe primeiro o JAR com asas e depois o antigo sem o canal. O servidor usa o atual em todas as etapas. Um único UUID entra primeiro com o cliente antigo e reconecta com o atual. O roteiro confere saldo, reservas, extrato, recibos e inventário. Após comprar a primeira asa e reiniciar, um segundo crédito de laboratório permite testar a segunda asa. Uma sonda descartável no cliente retira o receptor pelo Fabric com a confirmação aberta. A sonda existe apenas no diretório temporário do cliente de teste. Guardar capturas, pares de JSON, hashes e logs.

O roteiro usa as bibliotecas já instaladas, LuckPerms, Fabric API, Xvfb e o aceite local do laboratório vanilla. Não usa mundo ou contas reais. Para reverter em homologação, interromper novas compras, preservar backup consistente da economia, retornar o JAR anterior e manter os recibos para conciliação. Não restaurar apenas o saldo. Nenhum dado de produção foi alterado.
