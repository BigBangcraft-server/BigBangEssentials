# Mochilas permanentes • Fabric 1.21.1 • armazenamento v1

Em desenvolvimento, desligado. Base da vitrine 3f37c59d. Nenhuma mudança de preço, de renderizador ou de protocolo. O cliente usa o baú de seis linhas do jogo.

## Contrato e uso

- A vitrine continua responsável pelo débito de 25 gemas. A leitura da carteira exige UUID, chave permanente do produto da categoria BAG, valor exato, débito e sucesso. Não consulta a skin equipada. Cada um dos 12 produtos pode abrir um único inventário de 54 espaços, até 648 espaços no conjunto atual.
- A primeira consulta ordena os produtos por data de recibo e desempata pelo ID. A numeração fica registrada no jogador. Compras posteriores são anexadas. Revogar bloqueia o número e preserva os itens. Reativar o mesmo produto recupera o número. A ordem inicial usa as datas disponíveis no backend após eventual migração.
- Sem recibos, o comando não cria inventário. Com um recibo, `/mochila` abre diretamente. Com vários, mostra o seletor. `/mochila 2` abre a segunda se autorizada. As lacunas após revogação são intencionais.
- Clique e Shift+clique movem uma pilha inteira. Clique direito move uma unidade. Falta de espaço cancela toda a transferência. Arrastar, jogar fora, trocar pela tecla numérica e usar ícones como itens estão desativados. O cursor permanece vazio.
- O servidor consulta recibos fora da thread de jogo ao abrir, selecionar e transferir. Confere a sessão novamente ao aplicar a resposta. Uma operação por UUID, uma transferência a cada dois ticks, prazo de dois segundos. Reconsulta em repouso a cada 40 ticks. Uma leitura já concluída não equivale a travar a carteira contra revogação administrativa concorrente. Antes de manutenção ou estorno, bloquear a sessão e aguardar o fechamento.
- Acesso em sobrevivência no mundo principal, fora de batalha, combate, eventos, instâncias, torneios, dungeons, raids, Safári e recuperação de arena. Reutiliza ActivityGates do Addons servidor. Incompatibilidade bloqueia o serviço. Não exige Addons para desenhar essa janela nem asas equipadas.

## Integridade e operação

A árvore `BigBangEssentialsData.BackpacksV1` contém Owner, Order e os slots de cada ID. A cópia no respawn permanece ativa com o comando desligado. A leitura recusa formatos desconhecidos e slots inválidos. Nova gravação exige ida e volta dos itens pelo codec do jogo e limite de 512 KiB estimados por mochila. Snapshot da mochila e inventário do jogador usam o mesmo arquivo vanilla de playerdata e o mesmo serializador de PlayerDataStorage. O commit grava temporário no diretório do jogador, força os dados e substitui o arquivo atomicamente. Falha antes da substituição reverte as mudanças em memória. A sincronização do diretório é tentada após o commit. Em FS sem suporte a fsync de diretório não há garantia adicional para queda elétrica. O arquivo .dat_old continua sob responsabilidade do jogo.

Escopo de atomicidade limitado ao arquivo desse jogador. Não compartilhar playerdata entre escritores concorrentes, proxies com login simultâneo ou plugins que restauram inventário separadamente. Não há transação distribuída com blocos, entidades, a carteira ou snapshots globais do mundo. Medir a latência de escrita síncrona e validar restauração completa do playerdata antes do GO.

- Comando e armazenamento exigem `bigbangessentials.mochila.storage`, ausente por padrão. O registro de disponibilidade em Wardrobe.installBagStorage depende da prova de substituição atômica e das integrações. Uma falha de E/S bloqueia o serviço até diagnóstico e reinício controlado.
- A autorização de venda separada `bigbangessentials.gems.wardrobe.bags` permanece desligada. Não alterar os demais controles da vitrine. Fechar vendas conserva o acesso aos recibos válidos.
- Rollback operacional desliga vendas e comando, mantém o código de cópia no respawn. Antes de remover o módulo, salvar o playerdata completo e migrar os conteúdos. Não restaurar somente um lado de uma transferência.

## Testes

1. Executar `bash tools/mochila/check.sh` com Java 21. Verifica o índice de 12 IDs, revogação, recuperação, 50 mil combinações de pilhas e interrupção de escrita. A compilação focal usa o classpath já mapeado do Fabric e classes compiladas de common.
2. Após HML21 e reserva exclusiva, gerar o JAR Fabric em cópia isolada com a numeração definida pela coordenação. Validar o par com o Addons da vitrine. Não reutilizar mundos, contas, gemas ou configurações pessoais.
3. Preparar uma cópia do fixture da vitrine com `python3 tools/mochila/prepare_pair.py <colecao20> <destino-novo>`. Isso não inicia processos do jogo. Usar apenas o ambiente descartável da vitrine, com BMC_LAB_PROJECTS apontando aos projetos locais, namespace de rede somente loopback e argumento final --paid. O script de ensaio confere as compras em carteira MySQL temporária, isolamento de dois clientes, clique e Shift, inventário cheio, acesso repetido, recuperação de arena pendente, queda abrupta do servidor descartável após transferência confirmada, contagem e identificação de itens nas duas mochilas após reinício, desconexão, reconexão, veto de valor inválido, recuperação e dimensão. Não executar esse roteiro em outro banco.
4. Completar em laboratório as falhas forçadas de processo antes/depois do rename, morte/respawn, mesma conta reconectando durante consulta, perda de banco no clique, itens com componentes, tentativa de arraste e teclas, snapshot de arena pendente e trocas de atividade nos vetos. Conferir soma e componentes em ambos os lados, inclusive após recarregar o mundo. Registrar TPS e tempos de gravação. Estes ensaios e o par gráfico estão pendentes de lock.
