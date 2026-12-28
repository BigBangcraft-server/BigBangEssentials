# Carteira de gemas e EasyVIP

A integração exige MySQL, carteira ativa, -Dbigbangessentials.gems.shop=true e -Dbigbangessentials.gems.easyvip=true. Deixar pixSandbox desligado. No arquivo gem-shop/packages.properties configurar enabled=true, approved=true e a tabela abaixo. Para suspender novas vendas sem impedir a entrega de pedidos pagos, usar enabled=false na tabela e manter o serviço da carteira ativo. Ver docs/integrations/bigmoncraft-gems.md no EasyVIP.

    p1=50,990
    p2=110,1990
    p3=240,3990
    p4=520,7990
    p5=1100,14990

Cada preço novo exige outro SKU e preservação da versão antiga para conciliar pedidos anteriores.

## Ensaio descartável

Compilar antes o módulo common do EasyVIP compatível. Executar no diretório do Essentials com JDK 21, Gradle offline, MySQL local descartável, rede isolada e EASYVIP_TEST_ROOT apontando para o checkout compilado do EasyVIP. O comando python3 labs/gem-pix/mysql-test.py usa apenas a infraestrutura descartável de banco quando essa variável está definida. A propriedade Gradle easyVipFixture adiciona somente classes de teste. Não incluir credenciais reais.

O ensaio usa cliques do menu e serviços reais dos mods, com jogador, transporte da loja e respostas de pagamento simulados. A assinatura HTTP é exercitada em testes separados do EasyVIP. Um ensaio com cliente, catálogo publicado e confirmação do provedor ainda deve validar a experiência completa.
