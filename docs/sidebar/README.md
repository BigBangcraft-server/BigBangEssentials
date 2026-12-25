# Placar nativo do Porto

Recurso do BigBangEssentials Fabric 1.21.1. O servidor cria o arquivo `world/serverconfig/bigbangessentials/sidebar-porto.yml` desativado. A configuração padrão usa o visual C, com título BigMonCraft, saldo, missão fixada, jornada e treinador. Não há subtítulo. O cliente fornece o fundo. A contagem textual de insígnias substitui a barra gráfica. Nenhum JAR experimental deve ser instalado.

## Ativação futura

1. Integrar a adaptação de compatibilidade à versão consolidada do modpack e instalar a versão do Essentials com o módulo no BigMonCraft em janela aprovada. Preservar os JARs e a configuração anterior. Não instalar no proxy.
2. Copiar o modelo de fabric/src/main/resources/sidebar-porto.yml para o caminho acima somente no servidor do Porto. Definir `enabled: true` e `visible: true`. Recarregar com `/bbsidebar reload` via console ou nível 4. O comando recarrega apenas este arquivo. Um erro mantém a configuração em vigor.
3. Ajustar título, linhas, ordem, espaçamento e cores no YAML. Admitem-se de 1 a 15 linhas de até 96 caracteres no modelo. Usar aspas, linha vazia para espaçamento, &0 a &9, &a a &f, &l, &o e &r. O Minecraft define fundo, posição e escala. Não há controle de colisão com minimapas de terceiros. Preferir o capítulo em linha própria.
4. Campos disponíveis nas linhas são `{money}`, `{badges}`, `{chapter}`, `{cap}`, `{rank}`, `{medals}` e `{elo}`. Money usa o saldo pessoal do EconomyManager. Insígnias e capítulo seguem as seis insígnias e os marcos do catálogo Porto. A graduação e os dados competitivos vêm de trainerRankSummary. O limite vem de PlayerState do RCT. Um traço indica campo indisponível. Atualizações de dados a cada 40 ticks. A primeira falha isolada da economia mantém a leitura anterior.
5. Para ocultar só as estatísticas, manter `enabled: true` e definir `visible: false`. Para voltar ao comportamento anterior, usar `enabled: false` e recarregar. Não há migração de dados.

## Compatibilidade

O cliente legado guarda ObjectivePins localmente e o renderer muda para a esquerda ao detectar uma sidebar. Suprimir os pacotes de missões prejudicaria o rastreador e o GPS. A mudança única no cliente envia um booleano de disponibilidade e visibilidade no canal `bigbangessentials:sidebar/visibility_v1`. O canal opcional `bigbangessentials:sidebar/pins_v1` leva no máximo quatro chaves de missão (campanha e três manuais), com o destino do GPS primeiro. O cliente não fornece textos de exibição, UUID, saldos, progresso ou resgate. O protocolo existente das missões permanece intacto.

Sem negociação nenhum pacote de placar é enviado. Clientes antigos continuam vendo somente o painel antigo. Cliente novo com Essentials antigo também usa o painel antigo. Para cliente compatível no Porto, o objetivo privado sem slot `bbe_hud_owner` desativa só as estatísticas antigas. O objetivo privado `bbe_pins` só suprime os pins locais enquanto o Essentials exibe linhas validadas. A rota permanece no Addons. O objetivo privado `bbe_porto` usa o slot SIDEBAR sem registrar objetivos na tabela global. Reservar os três nomes. Somente linhas alteradas são reenviadas. Ao ceder espaço, remover apenas o objetivo próprio, sem limpar o slot alheio. A preferência /placar, batalha, expedição e visibilidade do Minecraft seguem respeitadas. Nenhuma integração com TAB ou Velocity.

Ao homologar, conferir login, troca de mundo, reconexão, /placar, F1, pins e GPS, batalhas, expedições, placar de equipe e arena existente. Comparar a leitura de Money com a carteira do jogador e conferir o capítulo de maior largura no modpack final.

## Objetivo ativo

O título é seguido diretamente pelo Money. Use uma linha literal `'{missions}'` para posicionar o bloco da missão. Sem seleção a linha desaparece. A leitura usa Missions.sidebarObjective, o catálogo e a progressão do próprio jogador no servidor. O Essentials consulta somente as chaves selecionadas a cada cinco ticks. Chaves inexistentes, missões bloqueadas, ciclos vencidos e recompensas já recebidas não produzem linhas. A conclusão pode mostrar a ação de resgate enquanto o pin permanece selecionado. A troca de etapa acompanha a seleção da campanha no Addons.

O destino ativo recebe título, progresso e orientação. Os demais mostram título compacto e progresso. Com missão, o painel remove espaços vazios acima de 13 linhas para dar folga ao minimapa. Acima de 15 linhas saem as últimas estatísticas. Mantenha a Jornada antes das estatísticas secundárias. Sem o marcador de configuração, sem suporte à API ou ao ceder lugar à arena, o rastreador do cliente continua disponível. Não é preciso recompilar o cliente para editar o template. A fonte de missões continua sendo o Addons. Na migração inicial, atualizar Addons de ambos os lados e Essentials do servidor. Configuração antiga de laboratório existente deve ser substituída pelo novo modelo depois de um backup.

## Evidência de laboratório

Em 24/12/2026, 11 testes do módulo e 198 do Addons passaram. O teste local Fabric 1.21.1 utilizou uma conta descartável, Addons com adaptação da revisão daeea1e, Essentials de laboratório, Cobblemon 1.8.4, Gyms 0.5.4 e RCT 0.19.2-beta. A janela de 960 × 640 em escala 2 exibiu o placar abaixo do minimapa e os objetivos no próprio placar e à esquerda durante a arena. A carteira passou por 0, 12.450 e 123.456.789.012.345 sem truncamento. O limite de treino era 15, medalhas 0 e Elo 500. A arena assumiu o slot e o placar retornou após a liberação. Verificados também F1, /placar, recarga, YAML inválido e troca para o Nether.

Na rodada de missões, a conta de laboratório usou o manipulador de fixação de ObjectiveHud para retirar, repor e combinar o objetivo de Lia com uma segunda missão. A invocação da visita pelo ponto de integração de NPC no servidor concedeu o pão e avançou para Abra a Jornada. /rota indicou a mesma etapa. A arena deixou o rastreador local ativo até a liberação do slot. As regras de resgate manual e troca de ciclo também têm testes unitários. A navegação completa pela malha do mapa real continua pendente.

O aviso de escolha do inicial suspende as estatísticas até abrir a tela. No laboratório o atalho M não abriu essa tela. A validação usou o comando oficial openstarterscreen para a conta de teste. Cliente anterior 0.8.10+map.1 manteve só o painel anterior. Não foram exercitados em jogo a troca de backend por proxy, combate, expedições, GPS guiado ou as escalas de todas as configurações do modpack final. Verificar também o atalho do inicial nesse conjunto.
