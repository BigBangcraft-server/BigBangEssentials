# Homologação externa de Orders

Estado em 26/12/2026 — preparado para revisão. A zona bigbangcraft.com.br usa Cloudflare. As consultas públicas A e AAAA para pix-hml.bigbangcraft.com.br retornaram NXDOMAIN. Não há validação pública de TLS nem callback genuíno nesta entrega. O EasyVIP usa a loja e a rota /webhooks/mercado-pago. A documentação anterior de Pix registra divergência entre o aplicativo do vendedor de teste e o do painel. Não editar o VIP, o domínio principal, as URLs existentes ou as credenciais compartilhadas.

## Pré-condições

1. Disponibilizar sessão autorizada da Cloudflare para a zona e acesso à aplicação de teste do vendedor MLB que emitirá o pedido. A aplicação genérica do painel e o simulador por si só não demonstram o vínculo. Usar somente uma aplicação de teste segregada com evento Order permitido. Se o painel não permitir evento automático de teste, registrar a limitação e interromper. Não substituir por produção.
2. Após revisão, em host efêmero isolado, reservar um túnel nomeado de teste exclusivo e CNAME pix-hml para esse túnel. Usar as regras de orders-hml.yml e manter o material de autenticação do conector fora do repositório. Nunca apontar para o servidor Minecraft, para o site ou para o portal. No laboratório, apenas o receptor temporário do teste deve ocupar 127.0.0.1:18763. Impedir reutilização da porta por terceiros durante a janela. Usar TLS público válido na borda e transporte autenticado do conector até a máquina isolada.
3. Exigir HTTPS e POST no caminho exato, bloquear outras rotas, tamanho acima de 16 KiB, conexões lentas, excesso de conexões e mais de 12 requisições por segundo na borda. Não registrar URL com query, cabeçalhos, corpo ou identificadores. Se os controles da borda não estiverem disponíveis, não abrir o ingresso. O arquivo de regras só seleciona host e caminho. O receptor também rejeita outros métodos e assinaturas inválidas. Não iniciar GemPortal nem abrir portas de entrada no host.
4. Validar regras offline com `bash tools/gem-hml/check-route.sh`. Conferir DNS e cadeia TLS pública sem ignorar erros. A partir de rede externa executar `openssl s_client -connect pix-hml.bigbangcraft.com.br:443 -servername pix-hml.bigbangcraft.com.br -verify_hostname pix-hml.bigbangcraft.com.br -verify_return_error </dev/null`. Verificar que histórico e preços não são acessíveis. Cadastrar apenas em modo teste a URL https://pix-hml.bigbangcraft.com.br/sandbox/gems/orders para Order, preservando query, x-signature e x-request-id.
5. No cofre do laboratório, montar arquivo privado absoluto, modo 0600, contendo apenas MERCADO_PAGO_SANDBOX_ACCESS_TOKEN, MERCADO_PAGO_SANDBOX_COLLECTOR_ID e MERCADO_PAGO_SANDBOX_WEBHOOK_SECRET da mesma aplicação de teste. Nenhum valor no chat, logs ou argumentos. PIX_LAB_SANDBOX_ENV aponta para o arquivo. O teste consulta /users/me e exige a tag test_user do vendedor MLB antes de criar a order.

## Ensaio explícito fora da implantação

Na raiz, com configuração privada já montada e a rota conferida, executar uma única vez no laboratório autorizado.

    PIX_LAB_EXPECT_CALLBACK=orders ~/.local/bin/codex-minecraft --leve -- python3 labs/gem-pix/mysql-test.py

O ensaio adicional abre o receptor temporário e cria um pedido fictício de 50 gemas por 990 centavos. Só passa se começar pendente e com saldo zero. Espera até 180 segundos por duas entregas assinadas do mesmo pedido com estado DONE, incluindo a primeira que efetivar o crédito. Selecionar reenvio no monitor do provedor após a primeira liquidação. A consulta autenticada GET confere o estado. O teste confere o diário, reabre o pedido e verifica o mesmo recibo, saldo 50 e um lançamento no MySQL. Contagem de entregas por si só não distingue reenvio manual, automático ou eventos sucessivos. Anexar evidência sanitizada do monitor de Orders com horários e respostas, sem IDs privados. Não considerar um evento do simulador como liquidação.

Sem entrega, o teste falha mesmo que uma consulta independente pudesse recuperar o saldo. Registrar o estado no monitor antes de novo ensaio. O executor descarta os bancos ao sair. Conservar só os resultados sanitizados. O teste comum sem as duas variáveis usa o simulador local e também cobre timeout, repetição da intenção de criação, cancelamento, revisão de estorno e recuperação do crédito.

## Retirada

Desabilitar somente a notificação dedicada de teste, remover o registro DNS de homologação e interromper o conector antes de liberar o host isolado. Revogar o acesso temporário do túnel e remover a montagem de segredos. Confirmar ausência da rota e preservar o relatório. Não alterar o webhook compartilhado. Cobrança real permanece desligada.

[Documentação de notificações de Orders](https://www.mercadopago.com.br/developers/pt/docs/checkout-api-orders/notifications)
