# Prova dos 13 benefícios pessoais em servidor dedicado

Em 26/12/2026 a conta offline AsaSol entrou no Fabric 1.21.1 com Cobblemon 1.8.4, Cobbreeding 2.4.1, Eventos 0.4.0, Instances 1.0.0 e Leaderboards 0.1.0. O ensaio usou rede privada com apenas loopback e mundo descartável. O laboratório creditou 650 gemas fictícias e gerou 13 recibos de 50 pelo GemShop durante a preparação, sem jogadores, com o sinalizador local de loja em um bloco try/finally. Confirmou sales=false antes da conexão. O código do ensaio fica fora do JAR distribuído.

A referência de servidor é Essentials 1641, commit 616215a8, SHA-256 5814376d76035f28a8bce4364585a91f80431bbe8a40be1670a3647e53cfa931. Addons Vitrine.2 tem SHA-256 3239c1e1caebfbd472de5ccc5368c620aa81d12c85e657843be8b23a64f23ab1. Os dois e Leaderboards coincidem com os arquivos do manifesto HML20. Conferimos o manifesto inteiro separadamente. A prova com usuário utiliza os módulos listados em manifest, sem Skills, Dungeon, Safari ou BigBangFishing. O boot anterior com 241 IDs do HML20 foi sem jogador. O mod adicional de teste alteraria esse inventário. Mantivemos a proteção de integridade intacta. Não extrapolar os resultados para o pacote completo, para o build 1651 de faixas naturais ou para um cliente gráfico.

## Resultado individual

GO local significa que a alteração medida no servidor bateu com a regra. Todos permanecem sem GO comercial e sem GO para produção. As pausas são do relógio de jogo, compartilhadas entre trocas. O candidato usa as linhas de wing-lab.properties dentro do JAR. Não há chave comercial individual nem recarga externa dos valores. O valor zero na coluna de pausa indica cada ação elegível.

| Asa | Efeito configurado | Pausa | Medição sem → com asa | Decisão local |
|---|---|---:|---|---|
| 01 Monarca Solar | HUNGER_SAVING 10% | 0 | Exaustão por 1 m de corrida em terra 0,100 → 0,090 | GO |
| 03 Véu Fantasma | FISH_WAIT_SAVING 5% | 0 | Espera inicial do anzol vanilla sem isca 103 → 98 ticks, arredondada para cima | GO |
| 05 Fada do Orvalho | REST_REGEN 10% | 60 s | Recuperação natural em 10 ticks de alimentação 1 → 1,1 HP. Limite extra de 1 HP | GO |
| 06 Ametista Imperial | MINING_SPEED 5% | 0 | Atributo de quebra com picareta 1 → 1,05 | GO |
| 07 Maré de Coral | SWIM_SPEED 10% | 0 | Em água, eficiência 0 → 0,06226649. Em terra volta a 0. Velocidade terminal calculada 0,20 → 0,22 | GO no atributo |
| 08 Fênix de Brasa | ROCKET_SAVING 5% | 60 s | Após uso em voo de foguete simples, restaram 1 → 2 de dois | GO |
| 09 Geada Boreal | EGG_PROGRESS 10% | 0 | Ovo com 1000 ticks, após atualização do Cobbreeding e deslocamento de 0,12 bloco, restaram 980 → 978 | GO |
| 10 Flor de Lótus | HARVEST 5% | 30 s | Quebra manual de trigo maduro, ganho imediato no inventário 0 → 1 | GO |
| 11 Serafim Dourado | FEATHER_FALL 10% | 30 s | Queda de 13 blocos 10 → 9 HP de dano. Limite de redução 2 HP | GO |
| 12 Morcego Rubro | BALL_SAVING 5% | 60 s | Após consumo confirmado e falha BROKEN_FREE, restaram 1 → 2 bolas | GO no evento |
| 13 Engrenagem a Vapor | CATCH_RATE 5% | 30 s | Taxa do evento com bola comum 100 → 105, teto 255. Não representa cinco pontos percentuais de probabilidade | GO no evento |
| 14 Raio Cobalto | WALK_SPEED 5% | 0 | Velocidade de movimento no chão 0,100 → 0,105 | GO |
| 15 Lua Crescente | WILD_XP 5% | 30 s | Pokémon do titular recebeu 100 → 105 XP. Foram 42975 → 43075 → 43080, em duas etapas | GO nos eventos |

A conta usou comandos de jogo e recebeu pacotes reais do Addons. Após cada reconexão, o bot de protocolo registra o canal e consulta /asas sem indicar o modelo. A consulta recuperou a seleção persistida. Sem a consulta, o registro tardio do canal pelo bot deixou a seleção inativa. Não foi demonstrada restauração automática no cliente Porto. Cada ciclo verifica nova sessão, espera inicial, retomada, rejeição durante instância real, marca de liga, inscrição em evento, recusa de pontuação de pesca e retorno aos atributos neutros após desativação. A versão de Eventos do HML20 antecede EventArena. O ensaio confirma o veto por participação e a marca de liga, sem partida física numa arena, torneio, ginásio ou raid. Não se mediu deslocamento no cliente.

Os métodos e mixins reais foram acionados com condições controladas no servidor. Para as três chances de 5% a semente 4640 produz 0,0491606776. Isso prova o caminho positivo sem estimar a distribuição. Água e ovo usam atualizações controladas no mesmo tick. A captura usa lançamento real, alvo selvagem com causa atribuída na fixture, evento publicado e término de falha controlado. XP usa Pokémon da equipe real, batalha PvW construída em memória, ganho via Cobblemon e eventos publicados. Não houve caçada espontânea, duelo completo no Showdown ou validação de animações. Os ticks foram acelerados a 120 por segundo sem alterar os limites do código.

## Reprodução

Executar exclusivamente no laboratório local com Java 21, bibliotecas de 1.21.1 instaladas, Mineflayer de BigBangDungeon e cópias dos módulos de teste. Com o diretório da entrega definido em STAGE, usar uma pasta de evidências nova.

    flock -w 120 /tmp/bigmoncraft-finalizacao-20261226.lock codex-minecraft --leve -- unshare -Urn python3 -B tools/wing-perks/game/run.py /tmp/prova-asas-nova "$STAGE"/mods/*vitrine.2-server.jar "$STAGE"/mods/*1641.jar

A opção --compile ao fim apenas compila a fixture. O roteiro consolidado empacota os casos estaticamente. Na sessão original eles foram compilados separadamente e acionados em etapas no mesmo processo. Para conferir os registros dessa sessão, usar python3 -B tools/wing-perks/game/verify.py CAMINHO_DO_LOG. O verificador deve emitir treze linhas PASS.

A única opção de participação é -Dbigbangessentials.wings.trialPlayer=UUID_DO_TESTADOR. O ensaio exige PvP desligado, um jogador, UUID excluído no ranking antes do boot, bigWingFlight ativo, recibos válidos e equipamento. A ausência da opção desliga o mecanismo. Não copiar o mod de teste, as configurações de laboratório nem seus dados para um servidor público.

O foguete foi poupado no tick 60272 e consumido no 60320 com o mesmo sorteio. A troca para Raio Cobalto manteve a velocidade em 0,100 no tick 61150, durante a pausa compartilhada. A velocidade chegou a 0,105 no tick 61811 e voltou a 0,100 ao desativar. O servidor descartável terminou normalmente às 11h56 BRT.
