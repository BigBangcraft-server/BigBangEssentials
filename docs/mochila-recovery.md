# Retirada assistida após revogação definitiva

**Desligada por padrão. Compilação e homologação em jogo pendentes.** A rodada da Vitrine foi interrompida por pressão de memória e swap antes da validação deste fluxo. A integração ao código não autoriza instalação nem ativação. A mochila mantém seus 54 espaços e o número original.

## Decisão operacional

| Situação | Procedimento |
|---|---|
| Venda pausada, recibo válido | Acesso normal do proprietário. Não emitir autorização. |
| Carteira inacessível, erro de consulta, divergência de valor ou contestação em aberto | Bloquear e investigar. A ausência de prova de compra sozinha nunca autoriza entrega. |
| Revogação provisória | Conservar os itens no número original. Após restituição do recibo válido, usar o fluxo normal. |
| Revogação definitiva confirmada pela equipe | Conferir o caso autorizado, titular e conteúdo. Depois da homologação, permitir uma retirada assistida por lote. |
| Não há itens ou espaços vazios | Nenhum movimento. O jogador deve liberar espaços antes de repetir a solicitação. |

O fluxo não movimenta gemas, não oferece a mochila à venda, não restaura o recibo e não cria acesso permanente. A autorização exige controle administrativo do sistema de arquivos. A identidade digitada no registro serve para correlação com o chamado e os logs do operador. A autorização efetiva vem da conta do sistema operacional, não desse texto. Não usar em ambiente onde terceiros possam escrever na pasta do mundo.

## Fluxo em laboratório isolado

1. Aguardar memória estável e reserva exclusiva do laboratório. Criar um candidato isolado a partir da revisão integrada e usar apenas contas, carteira e mundo descartáveis. São necessários os dois opt-ins `bigbangessentials.mochila.storage` e `bigbangessentials.mochila.recovery`. Ambos ausentes por padrão. A flag de vendas é independente e deve permanecer desativada.
2. O operador confere titular, ID, índice existente, autorização do caso e confirmação de revogação definitiva no backend. Não reativar recibo, trocar inventário ou processar outra intervenção simultaneamente. Não há transação distribuída entre carteira e playerdata.
3. Somente o operador autenticado publica no mundo de teste um arquivo regular privado em `bbe-backpack-recovery/<uuid-do-titular>-<id-do-produto>.grant`. Diretório 0700, arquivo 0600, mesmo proprietário do mundo, sem links. Usar arquivo temporário novo e publicação atômica sem sobrescrever autorizações existentes. Registrar quem autorizou no controle de acesso externo. O programa não emite permissões. Formato de uma linha, campos separados por espaço simples:

```text
v1 <uuid-único-do-caso> <uuid-do-titular> <mochila_id> <número> <expiração-unix-segundos> <referência-do-operador>
```

4. Usar UUIDs canônicos e referência alfanumérica de até 48 caracteres, também aceitos ponto, hífen e sublinhado. Expiração futura em no máximo 600 segundos na hora da leitura. Cancelar arquivos expirados ou superados pelo retorno do recibo. Um ticket por lote, sem reutilização.
5. O próprio jogador conectado solicita `/mochila recuperar <número>`. A consulta assíncrona exige carteira disponível e ausência do produto nas duas leituras de direitos. O servidor vincula UUID da conexão, número do índice persistido e ID permanente. Não aceita destinatário, pilhas, IDs ou slots indicados pelo cliente. Confere janela, cursor, sessão, dimensão e bloqueios de atividade antes e depois da autorização. O mesmo ActivityGuard bloqueia arena, restauração pendente, dungeon, raid, Safári, combate e instâncias.
6. Sem abrir GUI, retira pilhas inteiras por ordem de slot para espaços vazios do inventário normal. Nunca usa armadura, mão secundária ou chão. Até 36 pilhas por lote, sem mesclar nem sobrescrever. O excedente fica na mochila e exige outro ticket. Nenhum depósito pela recuperação. O número e os demais produtos permanecem intactos.

## Auditoria e reconciliação

- A pasta de cada ticket é exclusiva e impede reuso. O arquivo `<uuid-do-titular>.pending` bloqueia outro lote até a conclusão. A pasta privada guarda a autorização consumida, `before.nbt` com o jogador integral antes da mudança e `intent.nbt` com titular, produto, índice, operador, horário, ticket e slots de origem e destino. Proteger as cópias como dados privados, sem anexá-las a logs ou notas públicas. Manter a pasta de ticket como registro de uso mesmo após expirar a retenção dos dados privados.
- O inventário, o conteúdo restante e `BigBangEssentialsData.BackpackLastWithdrawalV1` são gravados na mesma substituição atômica de playerdata. O serializador deve preservar cada pilha e seus componentes. O último marcador acompanha o respawn. Uma falha anterior ao rename reverte as alterações em memória. Depois do rename, falha no registro auxiliar não desfaz a entrega.
- Após confirmação, gravar `committed` e liberar a trava de retirada. Se faltar confirmação, bloquear novos tickets, suspender a sessão para análise e comparar marcador no playerdata, intenção, inventário, conteúdo remanescente e backup. Se o ticket já estiver no playerdata, não entregar novamente. Se o estado anterior estiver integralmente preservado, arquivar o incidente e liberar outro ticket apenas após revisão administrativa. Em caso ambíguo, manter o bloqueio. Nunca importar uma pilha isolada do backup nem restaurar automaticamente um playerdata antigo.
- Desligar somente o opt-in de recuperação para suspender novas solicitações. Preservar tickets, dados e backups. O teste de crash deve medir também a durabilidade do sistema de arquivos e a latência da gravação síncrona.

## Roteiro de aceite com a Vitrine

1. Executar `bash tools/mochila/check.sh` e build do Fabric com a numeração reservada. Confirmar ausência do comando com a flag desligada e a compatibilidade do esquema com ambos os leitores.
2. Com dois clientes descartáveis, verificar titular incorreto, troca de número e produto, ticket ausente, expirado, repetido, permissões inválidas, carteira indisponível e valor incorreto. Um recibo com débito positivo de valor incorreto deve vetar a retirada. Para testar revogação efetiva, usar o estado revogado do backend descartável, não uma alteração de valor.
3. Exercitar 54 pilhas com metadados distintos, duas mochilas, inventário cheio e lotes de 36 e 18. Conferir soma, conteúdo serializado, número, ausência de depósitos e isolamento do segundo jogador. Tentar cliques concorrentes e reconectar durante a leitura.
4. Validar vetos com arena ativa, recuperação pendente, dungeon, Safári e raid. Trocar dimensão e iniciar combate enquanto a consulta aguarda. Reativar o recibo antes de uma nova solicitação e exigir acesso normal só ao saldo de itens restante.
5. Interromper o servidor descartável antes do backup, antes do rename, depois do rename e antes de concluir o registro externo. Simular disco cheio e falha de serialização. Conferir bloqueio, reconciliação e ausência de duplicação em cada caso. Anexar evidências do teste, versão e hash do candidato. Aguardar autorização separada para implantação e ativação.
