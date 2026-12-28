# Pix de gemas • laboratório BigMonCraft

O source set inclui o módulo exclusivamente com -PgemPixLab=true. O JAR de homologação inclui PixFabric e um receptor HTTP restrito ao loopback. O JAR padrão não inclui esse código. Sem dependência da loja. Não incluir no rollout de asas 1628/porto.5. O laboratório é de instância única e banco privado. A origem pix_sandbox só pode ser ligada a uma carteira descartável. As propriedades enabled e approved precisam permanecer falsas. O preço de uma asa equivale ao pacote de 50 gemas.

|Gemas|Centavos BRL|Preço|Economia sobre 19,8 centavos por gema|
|---:|---:|---:|---:|
|50|990|R$ 9,90|R$ 0,00|
|110|1990|R$ 19,90|R$ 1,88|
|240|3990|R$ 39,90|R$ 7,62|
|520|7990|R$ 79,90|R$ 23,06|
|1100|14990|R$ 149,90|R$ 67,90|

As quantidades incluem toda a vantagem. Nenhum bônus adicional é creditado. Recarregar a tabela apenas ao abrir nova instância. A confirmação compara a oferta e grava uma cópia por pedido. Um UUID de intenção criado no servidor vincula pacote, dono autenticado, BRL e valor ao external_reference. A resposta do provedor não fornece o UUID do jogador nem o SKU. Nunca aceitar intent, dono, preço ou saldo vindos do cliente.

## Referências e fronteira

EasyVip comum usa ShopService, checkouts e pix do backend web. PrivatePixMap foi adaptado com ID separado. O backend usa MercadoPagoOrders para Orders, /users/me e GET de verificação. O catálogo legado da loja e a recompensa gems_50 do EasyVip não vinculam esses pedidos ao ledger do Essentials. Não habilitar entrega dupla. Nenhuma chave foi copiada para o código. O laboratório fala o mesmo protocolo diretamente. Não há dependência de BigBangCraft.store.

[Orders Pix](https://www.mercadopago.com.br/developers/en/docs/checkout-api-orders/payment-integration/websites/pix) e [assinatura de notificações](https://www.mercadopago.com.br/developers/en/docs/checkout-api-orders/optional-notifications).

## Teste local

Execute bash check.sh com JDK 21, build comum existente do BBE, dependências em cache, JNA e libqrencode.so.4. O teste compila o menu e o adaptador DatabaseGemsService, usa SQLite temporário, carteira simulada idempotente e JSON fictício em memória. Não instancia SandboxOrdersHttp. Não inicia o jogo. Testa QR, recuperação após timeout e queda entre crédito e recibo, assinatura, duplicidade, alteração de oferta, discrepâncias, estorno, cancelamento e expiração. A simulação de reinício reabre o arquivo com uma nova instância, mantendo a carteira simulada.

## Build e resultados • 25/12/2026

Na raiz da worktree, execute em laboratório isolado.

    ~/.local/bin/codex-minecraft --leve -- ./gradlew --offline --no-daemon --no-parallel --max-workers=2 -PgemPixLab=true :common:jar :common:test --tests '*GemPixSqlTest'

Dois testes passaram sem falhas ou omissões. O segundo usa DatabaseManager e DatabaseGemsService com migrações e arquivo SQLite descartável. Uma falha SQL forçada reverteu saldo e operação. Após simular queda entre crédito e recibo e reabrir os dois bancos, 12 chamadas concorrentes ao mesmo serviço produziram uma operação consolidada de 50 gemas. As chamadas passam por um monitor por instância. Isso não testa competição entre nós. O JAR comum com classificador pix-lab inclui menu e configuração. O JAR comum padrão foi reconstruído e inspecionado sem ambos. Nenhum inclui Smoke ou SandboxProbe. Não instalar diretamente um JAR common como mod.

O vendedor brasileiro de teste foi confirmado por /users/me. Dois pedidos sintéticos de 990 centavos foram processados no sandbox com pagador fictício e carteira em memória. O primeiro foi retido para revisão porque a resposta não trouxe data individual de aprovação. O adaptador passou a aceitar last_updated_date como no VIP, somente com os dois estados processados e acreditados, valor e referência conferidos e dentro do prazo. O segundo foi de pendente a concluído e a reconciliação manteve um único crédito. O callback externo não foi configurado. Os testes HTTP e SQL foram separados.

A execução padrão de check.sh é offline. A opção explícita --sandbox seguida do caminho do arquivo de variáveis gera um pedido de teste. Usar somente com autorização e credenciais exclusivas MERCADO_PAGO_SANDBOX_ACCESS_TOKEN, MERCADO_PAGO_SANDBOX_COLLECTOR_ID e MERCADO_PAGO_SANDBOX_WEBHOOK_SECRET fornecidas fora do repositório. Não registrar respostas nem QR.

## Integração de 26/12/2026

O teste com o provedor usou jogador e conexão simulados, menu Minecraft e pacote ClientboundMapItemDataPacket reais, vendedor de teste confirmado e MySQL 8 descartável. O pedido de 50 gemas permaneceu sem crédito antes da confirmação e produziu uma operação no ledger após nova consulta e reconciliação. A suíte com respostas fictícias cobre os cinco valores, cancelamento, reinício, divergências, estorno e receptor HTTP em loopback. Uma falha na primeira tentativa de emissão gera nova tentativa com a mesma chave. A simulação registrou dois POST e um único pedido. Isso é distinto da repetição do crédito no ledger.

O webhook externo do provedor permanece pendente. O endereço de homologação existente não identifica uma rota de gemas. Não houve alteração no aplicativo do VIP. Para comprovar a entrega do provedor é necessária uma rota HTTPS exclusiva de teste ou encaminhamento autorizado e isolado, com preservação dos cabeçalhos e da query. Ver [notificações de Orders](https://www.mercadopago.com.br/developers/pt/docs/checkout-api-orders/notifications). A revisão de segurança independente e a autorização explícita de ativação são pré-requisitos para qualquer cobrança real.

### Escopo da revisão independente

- GemShopMenu, GemPixMenu e PrivatePixMap controlam a seleção, o valor exibido, o vínculo com a sessão e o mapa. PixFabric inicia apenas o perfil de teste. O cliente não escolhe a conta de destino.
- Orders e SandboxOrdersHttp conferem vendedor e ambiente, usam a referência de pedido e validam respostas da API. Webhook e GemPixLab recebem a notificação e solicitam nova conferência. A prova do pagamento é o GET autenticado.
- Pix registra a oferta, os estados, o vínculo com a resposta, a entrega e os recibos. A carteira é DatabaseGemsService. Examinar a falha entre crédito e gravação do recibo, reprocessamento e retenção.
- Smoke, GemPixMenuTest, GemPixSqlTest e GemPixMysqlTest separam emissão, simulação de cliente, persistência, duplicação e callback. Os testes não atestam o comportamento de um cliente gráfico ou do encaminhamento HTTPS externo.


Para a suíte com MySQL 8 descartável, use na raiz da worktree:

    ~/.local/bin/codex-minecraft --leve -- python3 labs/gem-pix/mysql-test.py

O script usa uma pasta privada, esquema aleatório, porta de loopback aleatória, credenciais descartáveis e nenhuma configuração MySQL do usuário. A suíte roda sem rede externa por padrão. PIX_LAB_SANDBOX_ENV apontando para um arquivo autorizado com somente as variáveis de sandbox habilita uma operação fictícia adicional. Não ativar isso em CI. A validação não depende de Docker ou de um banco real. A criação do pedido usa a mesma intenção ao recuperar um timeout. O ledger usa a chave pix:<intent> para recuperar uma falha após o crédito. São garantias distintas. CREDITING e DONE delimitam duas transações recuperáveis, sem atomicidade distribuída.

### Servidor descartável

1. Use exclusivamente o artefato Fabric com classificador pix-lab, Linux com libqrencode.so.4, JNA, servidor autenticado e instância única. Nunca copiar carteira real. Defina PIX_LAB_DIR como diretório privado gem-pix-lab-<sufixo>. O arquivo orders.db nesse diretório registra pedidos e notificações. A carteira deve ser wallet.db do mesmo diretório ou um MySQL descartável em 127.0.0.1, porta de teste diferente de 3306, usuário pixlab e esquema pix_lab_<12 hex>. Saldo inicial zero.
2. Use -Dbigbangessentials.gems.shop=true e -Dbigbangessentials.gems.pixSandbox=true. Não defina bigbangessentials.gems.sales. Instale gem-shop/packages.properties com a tabela e ambas as permissões reais falsas. Forneça apenas as três variáveis de teste indicadas acima e PIX_LAB_WEBHOOK_PORT na faixa de 1024 a 65535. Não enviar tokens por linha de comando. A falta de uma condição desativa o painel. O módulo não tem caminho de cobrança live.
3. A vitrine consulta GemPixMenu.available(), passa o pacote para a confirmação e oferece GemPixMenu.open(ServerPlayer) para status. Antes da emissão, a oferta é comparada com a tabela do servidor. O cliente recebe o preço e o total antes de confirmar. Agachar encerra o mapa temporário. Meus pedidos Pix mostra pedido, data, estado e recibo de crédito da conta atual. Os recibos de gasto ficam em Histórico de gemas. Identificadores exibidos são prefixos, não autorizam operações. Não há atribuição do gasto a um pacote específico, pois o saldo é fungível.
4. Para homologar eventos externos, use uma rota HTTPS de teste dedicada que encaminhe POST /sandbox/gems/orders?type=order&data.id=... ao loopback mantendo os cabeçalhos x-request-id e x-signature. Exigir limite de taxa, tamanho e tempo no proxy. O receptor rejeita duplicidade de parâmetro, verifica HMAC e tempo e busca o estado pelo GET oficial. Responde 200 após processamento, 401 para assinatura inválida e 503 para nova tentativa. A tabela notifications registra tentativas de pedidos vinculados. O corpo não concede saldo. Não redirecionar o webhook de VIP. Um POST local assinado não comprova entrega externa do Mercado Pago.
5. A reconciliação a cada 60 segundos funciona sem o jogador conectado. Antes de escalar, paginar consultas, limitar o acompanhamento de concluídos à janela de disputas e revisar a retenção dos registros. Para o cliente real, testar renderização do QR, permissões, reconexão e confidencialidade com dois jogadores.

### Consulta antes de entrar

precos.html é uma prévia local, sem login, JS ou rede. A página de moedas do catálogo legado descreve outro fluxo. A ferramenta opcional [gem-hml](../../tools/gem-hml/README.md) permite consultar preços e histórico por certificado de laboratório vinculado ao UUID, sem publicar rotas no site. O login comercial continua indisponível. Não publicar a prévia como checkout.

## Operação e ativação

Consultar em sessão administrativa somente leitura com parâmetro vinculado.

    SELECT id,sku,gems,cents,state,deadline,tx FROM pix WHERE id=?;
    SELECT at,state,tx FROM audit WHERE id=? ORDER BY rowid;

NEW incerto reutiliza a chave apenas dentro do prazo. EXPIRED oculta o QR e aguarda confirmação externa. Após prazo, criação sem vínculo fica em REVIEW. Divergência ou aprovação tardia exige comparar comprovante, merchant, UUID e histórico SQL sem reemitir. REVERSAL bloqueia nova compra da conta para análise. Não debitar nem devolver dinheiro automaticamente. Conferir saldo gasto e reservas, registrar decisão com operador e segunda aprovação. Qualquer compensação futura deve ter recibo único ligado ao crédito original. Não alterar registros à mão. Antes de produção definir tratamento de saldo já gasto, prazo de guarda e fluxo administrativo de desbloqueio.

Ativação exige homologação do servidor, aprovação de publicação do Pedro e revisão separada do caminho live, inclusive consentimento, origem privada dos dados de pagador, segredo do merchant autorizado, ambiente, política de estorno e migração. Não basta trocar uma flag. Para recuar, remover entrada de novas compras, manter reconciliação de pendentes e preservar banco, recibos e histórico.

### Mesma aplicação de teste do VIP

O laboratório usa Orders e as três variáveis de sandbox do VIP. Novas referências usam GEM seguido dos 32 dígitos hexadecimais da intenção. A chave de criação continua sendo o UUID original. O recibo usa pix:<UUID>. A coluna imutável ref_version preserva o UUID simples para pedidos anteriores, inclusive POST incerto. Faça backup consistente antes da migração. Para voltar ao binário antigo, suspenda novas intenções, reconcilie os pedidos e preserve diário e carteira juntos. Não abra o diário migrado com o binário antigo.

Pix.dispatch valida a assinatura antes de consultar o vínculo VIP pelo ORD normalizado. Apenas GEMS executa o processamento local. VIP devolve o evento ao fluxo original. INVALID deve ser rejeitado, UNBOUND requer nova tentativa e CONFLICT requer investigação. O prefixo sozinho não autoriza crédito. A rota exclusiva de gemas responde 404 a uma Order assinada sem vínculo local. O adaptador compartilhado foi testado com consulta VIP simulada e não está instalado no Rails. Nunca redirecione o tráfego de produção para o laboratório.
