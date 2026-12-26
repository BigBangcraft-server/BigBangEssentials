# BigMonCraft • consultas e notificações HTTPS de homologação

Ferramenta independente em Java 21. Não é empacotada dentro dos mods. A versão auditada em 00596532 cobre o receptor e a validação de Orders no Essentials. Este serviço de borda é novo e requer revisão à parte antes de qualquer exposição externa. Não usa contatos, sessões do painel administrativo ou credenciais do Mercado Pago.

## O que foi validado

- GET /precos lê cinco pacotes do arquivo escolhido para a homologação e recusa configurações que habilitam pagamento real.
- GET /historico exige certificado cliente de teste registrado explicitamente. O vínculo ao UUID vem do alias no repositório de confiança do servidor, nunca de nome ou parâmetro enviado pelo navegador. Não aceita query nem recebe um UUID pela URL. Exibe até 50 pedidos e 50 movimentações com hora de Brasília, estado, preço, quantidade, recibos abreviados e saldo após o lançamento. Não expõe UUID, dados do pagador, detalhes do QR ou IDs do provedor. Um comprador previamente habilitado pode consultar a página sem abrir o jogo. Não há login automático com a conta do site ou Discord.
- POST /sandbox/gems/orders?type=order&data.id=... preserva a query e os dois cabeçalhos de assinatura para o receptor em loopback do Essentials. O corpo não constitui prova de pagamento. A resposta depende do validador auditado, que verifica a assinatura e reconcilia o pedido conhecido por GET no provedor. O ensaio local testa a fronteira TLS e o validador de assinatura original, com um receptor de teste sem capacidade de chamar a API ou creditar.
- Testes novos em test.py e PortalTest.java com duas identidades e dados fictícios. O teste com MySQL cria sua própria pasta, conta limitada a SELECT, conexão TLS e instância temporária independente. Nenhum teste do portal gera um pedido no provedor.

Na raiz do projeto, com JDK 21, Python 3.11+, OpenSSL e os drivers locais em cache:

    python3 tools/gem-hml/test.py
    python3 tools/gem-hml/test.py --mysql

## Preparar um ambiente privado

1. Use exclusivamente um laboratório descartável com PIX_LAB_DIR chamado gem-pix-lab-<sufixo>. Restrinja o diretório à conta do serviço. Use o mesmo arquivo packages.properties do servidor de teste, com enabled e approved falsos. Reinicie somente a ferramenta de homologação após mudar a configuração.
2. Coloque o certificado TLS e chave do servidor em server.p12. Use um nome de host e certificado válidos no ambiente escolhido. Inclua em buyers.p12 somente certificados finais de compradores de teste, um por UUID verificado. O alias deve ser o UUID canônico em minúsculas. Nunca receber nem guardar as chaves privadas dos compradores. Não inferir vínculos do apelido. Autorizar somente usuários com acesso ao histórico. Ao revogar uma permissão, remover o certificado de buyers.p12 por substituição atômica. A próxima requisição verifica novamente o vínculo, inclusive em sessão TLS existente. Falha de leitura bloqueia o histórico. Inclusão ou troca de certificado exige reinício do auxiliar. Não há sincronização automática de permissões.
3. Forneça PIX_LAB_STORE_PASSWORD via cofre do laboratório para abrir os dois arquivos. A identidade do serviço precisa de acesso somente de leitura aos dados. A origem dos pedidos é orders.db. O ledger padrão é wallet.db. Para MySQL, prepare history-mysql.properties privado com as propriedades database, port e password de um usuário exclusivo pixhistory com SELECT apenas em bbe_gem_operations. Usar mysql-ca.p12 dedicado com a CA de teste e a mesma senha de abertura. Exigir VERIFY_IDENTITY com SAN IP 127.0.0.1, esquema pix_lab_<12 hex>, porta de loopback de teste diferente de 3306. Nunca reutilizar a configuração de banco do servidor de produção. Usar montagem somente para leitura no sistema operacional, quando disponível.
4. Defina três portas distintas. PIX_LAB_HISTORY_TLS_PORT atende somente o histórico com mTLS. PIX_LAB_ORDERS_TLS_PORT atende o catálogo e as notificações. PIX_LAB_WEBHOOK_PORT aponta para o receptor interno do mod no mesmo host. Os listeners ficam em 127.0.0.1. Não expor o listener interno. Se a ferramenta e o servidor estiverem em máquinas diferentes, esse arranjo não se aplica.
5. Compile apenas GemPortal.java e disponibilize no classpath sqlite-jdbc, slf4j-api e, se usado, mysql-connector-j. Probe e PortalTest são auxiliares de teste, excluídos do JAR.

    javac --release 21 -d classes tools/gem-hml/GemPortal.java
    jar --create --file gem-portal-hml.jar --main-class GemPortal -C classes .
    java -cp "gem-portal-hml.jar:$JDBC_LAB_CLASSPATH" GemPortal

## Evento genuíno de homologação

Para o ensaio do provedor, manter este portal desligado. A regra [orders-hml.yml](orders-hml.yml) encaminha somente o caminho exato para o receptor descartável do teste, sem dependência da porta de histórico. Ver [roteiro, limites e retirada](CALLBACK.md). O portal continua disponível em rede privada para ensaios locais independentes. Seus listeners têm filas, trabalhadores e limites de taxa distintos.
