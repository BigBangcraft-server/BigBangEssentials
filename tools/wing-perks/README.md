> Para a política multiplayer e a lista de ativação por ID, consultar [MULTIPLAYER.md](MULTIPLAYER.md). O histórico abaixo descreve o ensaio individual.

# Asas • proposta de integração após 1.0.14

Bases Vitrine 1630, Essentials 9e4933bd e Addons 957a721. Minecraft 1.21.1 Fabric, Cobblemon 1.8.4F. Todos os modelos custam 50 gemas. Nenhum benefício está ativo ou anunciado. O arquivo test.properties fica fora dos recursos. A política do ensaio Fabric usa wing-lab.properties dentro do JAR.

## Ensaio Fabric isolado

Os 13 conectores pessoais usam eventos Fabric, Minecraft e Cobblemon. As asas 02 e 04 passam pelo seletor e pelo sorteio natural do Cobblemon, com isolamento por titular. Todas continuam desligadas por padrão. Sem a propriedade JVM `-Dbigbangessentials.wings.trialPlayer=<UUID-do-testador>` nenhum jogador recebe bônus. Para testar usar mundo descartável, PvP desligado, somente o testador conectado, vitrine e vendas fechadas, Addons Vitrine.2, bigWingFlight ligado e recibos de laboratório. Não usar conta real. A propriedade não efetua compra nem cria recibo. Com BigBangLeaderboards o UUID precisa constar em excluded na configuração previamente carregada no laboratório. Não ligar em produção.

A consulta do Addons exige asa equipada, sessão atual, canal e regras de voo, sem necessidade de planar. O ensaio exige também 60 s iniciais após login ou respawn, no mínimo 30 s após troca, dano ou veto de voo, ausência de poções e de atributos concorrentes e ausência de proteção no chunk e nos oito vizinhos. O carregamento de BigBangRegions bloqueia o ensaio inteiro por precaução. A partir do build 1662, a conta individual renova a prova a cada dois ticks. O limite desde o início da consulta é de quatro ticks ou 200 ms, o que ocorrer primeiro. A verificação usa relógio monotônico. A autorização expira na consulta de elegibilidade. Atributos são limpos na atualização do servidor, que pode atrasar sob travamento. O retorno vazio ou a falha impõe nova consulta após 20 ticks. A troca e a desconexão invalidam a resposta pendente. Os resultados do 1661 descrevem a janela antiga de até 260 ticks. Falhas na consulta invalidam o recibo. O intervalo da cura é compartilhado entre trocas. Reconectar reaplica a espera máxima de 60 s.

O evento de sprint afeta somente a quarta chamada de exaustão em ServerPlayer.checkMovementStatistics de 1.21.1. Os dois caminhos de cura natural em FoodData.tick passam pelo mesmo limitador. Caminhada e mineração usam atributos transitórios com ID único. A loja continua com as descrições antigas e o mesmo preço. Retirar a propriedade e iniciar apenas o mundo descartável sem ela desativa o ensaio.

## Catálogo aprovado e limites iniciais de laboratório

O ID é wing_ seguido dos dois dígitos. As pausas propostas são mínimas, por UUID, compartilhadas entre trocas. Zero significa por ação válida, sem repetição do mesmo evento. As porcentagens de retorno de item são sorteios novos e independentes. As demais alteram a base original apenas uma vez.

| ID e modelo | Efeito | Pausa | Risco e integração necessária |
|---|---|---|---|
| 01 Monarca Solar | Exaustão ao correr ×0,90 | 0 | Médio. Isolar deslocamento a pé, excluir ataques, cura e saltos. |
| 02 Dragão de Jade | Probabilidade de spawn natural local ×1,10, raio 10 | 60 s | Alto. Redistribui a probabilidade entre posições válidas da espécie já sorteada, sem aumentar a população total. |
| 03 Véu Fantasma | Espera de pesca comum ×0,95 | 0 | Médio. Só anzol vanilla do dono, uma vez ao lançar, sem pesca Pokémon ou competição. |
| 04 Mariposa do Eclipse | Probabilidade natural de shiny ×1,10, raio 10 | 30 s | Alto. Reduz o denominador no sorteio natural original. Exige o mesmo jogador, causa e instância de propriedades. |
| 05 Fada do Orvalho | Cura natural elegível ×1,10, até 1 HP extra por aplicação | 60 s | Médio. Adaptador FoodData, somente cura já permitida, mínimo 18 de comida e 30 s seguros. |
| 06 Ametista Imperial | Velocidade de quebra com picareta ×1,05 | 0 | Médio. Atributo transitório, apenas mineração manual autorizada. Validar também a posição do bloco. |
| 07 Maré de Coral | Velocidade de natação ×1,10 | 0 | Alto. Água segue vedada ao voo. WATER_MOVEMENT_EFFICIENCY não mede velocidade linear. O servidor calcula a eficiência sincronizada que equivale a +10% em regime estável no sprint aquático vanilla sem encantamentos. Validar movimento no cliente antes de liberar. |
| 08 Fênix de Brasa | 5% de poupar 1 foguete simples consumido ao planar | 60 s | Alto. Excluir cargas explosivas, bestas, consumo grátis e cancelamentos. |
| 09 Geada Boreal | Progresso a pé do ovo em incubação ×1,10 | 0 | Alto. Cobbreeding 2.4.1. Na caminhada, aplicar 2 ticks extras somente quando o temporizador do mesmo ovo caiu 20. Ignorar reduções de 40 por habilidade. Excluir ovos de terceiros, veículos e AFK. |
| 10 Flor de Lótus | 5% de 1 produto extra em colheita madura manual | 30 s | Alto. Uma unidade comum diretamente ao dono, sem sementes, automação, sorte ou drops públicos. |
| 11 Serafim Dourado | Dano acidental de queda ×0,90, redução máxima 2 HP | 30 s | Médio. Adaptador de valor, excluir impulsos e dano provocado. |
| 12 Morcego Rubro | 5% de devolver 1 Poké Bola comum perdida em falha | 60 s | Alto. O uso deve consumir uma bola e gerar o projétil do jogador. Exigir retorno falso da captura e BROKEN_FREE. Sem devolução por erro de mira. |
| 13 Engrenagem a Vapor | Taxa de captura normal ×1,05 | 30 s | Alto. PokemonCatchRateEvent disponibiliza lançador, alvo e catchRate. Não é probabilidade final. Só tentativa individual exclusiva fora de batalha. |
| 14 Raio Cobalto | Caminhada no chão ×1,05 | 0 | Médio. Atributo transitório, sem corrida, veículo ou voo. |
| 15 Lua Crescente | XP de Pokémon próprio após vitória selvagem solo ×1,05 | 30 s | Alto. ExperienceGainedEvent.Post registra XP confirmado por participante. Após vitória e saída da batalha, esperar a asa voltar a ficar apta antes do crédito. Arredondar para baixo e descartar ao desconectar ou trocar. Sem doces, treino, partilha ou PvP. |

1,05× transforma 1% em 1,05%, enquanto 1,10× resulta em 1,10%. Um shiny hipotético de 1/4096 passa para cerca de 1/3724 nas tentativas elegíveis. Para spawn, só aplicar se houver probabilidade local real antes do sorteio. Nunca alterar agendamento global, distância mínima, pesos de todas as espécies, lotação ou taxa global. Sem candidatos válidos em dez blocos não há bônus. Uma chance já certa não gera outro Pokémon.

## Contrato com vitrine e integrador

GemShopMenu.category e confirm chamam WingBenefits.storefront(id, original). Preview(summary, cooldownSeconds, enabled) vem do servidor e não altera o preço. O provedor está ausente por padrão e todas as prévias retornam enabled=false. Manter a descrição original enquanto não houver certificação. Em homologação mostrar valor, intervalo, limite e restrições antes do débito. Exemplo futuro “Mariposa do Eclipse • shiny natural ×1,10 até 10 blocos • intervalo 30 s • só em área individual”. Um benefício por vez e apenas com a asa equipada. Não exigir protocolo novo para lore vanilla. Preservar WingFrame e o fluxo de compra.

O Addons servidor salva CHOICE, restaura após login e morte e valida o recibo com GemRights. O método novo WingServer.benefitCandidateV1(ServerPlayer) só lê a sessão no thread do servidor. Retorna vazio para sessão ausente, desconexão ou veto. O único caso especial é wing_07 nadando. flightStatus continua bloqueando água. Nunca aceitar um ID declarado pelo cliente. O Essentials deve obter o recibo via GemsApi.wingsAsync, rejeitar timeout, revisão ou conexão obsoleta e revalidar no evento. Não consultar banco por tick.

ActivityGates e FlightZones cobrem CombatTracker, BattleRegistry, Gyms e fila, Eventos, ranked, torneio, torre, raid, Dungeon inclusive presença física, Safári inclusive área protegida, instâncias e regiões. As permissões de voo não bastam para autorizar benefícios. Conferir FTB/BigBangRegions no jogador e alvo, PvP e áreas competitivas, buffs concorrentes e dano recente nos dois sentidos. Reiniciar a janela segura de 30 s ao reconectar ou receber dano. Falha ou ausência de prova veta. Impedir efeitos em regiões protegidas mesmo para membros. Limpar modificadores a cada veto, troca, morte, logout, troca de dimensão e recarga.

## Caçada local

PlayerSpawner.getUuid identifica o gerador. SpawnEvent.getCause/getSpawner permitem inspecionar a origem da entidade. O PlayerSpawnerMixin de FieldTools afeta pesos de incenso, sem criar propriedade exclusiva. ShinyChanceCalculationEvent não fornece por si só causa natural e isolamento. No Safári, Population usa SafariInstances.spawn com sessão própria, ledger, limites e sorteio independente. Não tocar nesse fluxo.

A extensão precisa correlacionar uma tentativa original e natural ao UUID e à revisão da sessão antes do sorteio. Exigir mundo igual, distância euclidiana ao quadrado ≤100, área permitida, somente o titular dentro do raio, interação e visibilidade privadas durante toda a vida da entidade e cap original livre. Sobreposição sempre veta. Nenhum tick, escolha por proximidade, rerrolagem, comando, isca ou spawn adicional. O titular deve estar sozinho num raio de 160 blocos. A tentativa deve vir de PlayerSpawner.tick com a causa original e o mesmo UUID. Influências não reconhecidas, incenso ativo e áreas protegidas vetam. O gancho permanente de incenso da Vitrine.2 só passa se estiver ocioso e pertencer a esse jogador. A entidade beneficiada é temporária, sem rastreamento por terceiros. A extensão de spawn não acrescenta uma tentativa se não houver posições locais e distantes elegíveis.

### Testes focais de Jade e Eclipse

Executar com Java 21 e os JARs FTB do perfil de laboratório. O teste de posição usa o seletor de Cobblemon com duas posições simuladas e pesos 4 e 6. A taxa esperada no raio passa de 40% para 44%. O teste de shiny usa checkRate com denominador 4 para observar 25% e 27,5%. Para a configuração 8192, a asserção determinística verifica o denominador 8192 / 1,10. O segundo checkRate, do tipo Tera, permanece intacto.

```sh
./gradlew --no-daemon --max-workers=1 --no-configuration-cache --configure-on-demand \
  -PftbMods="$MODS" -Pcobblemon_fabric_version_id=1.8.4F -I tools/wing-perks/native.gradle \
  :fabric:test --tests '*NativePositionTest' --tests '*NaturalWingTest' :fabric:remapJar
~/.local/bin/codex-minecraft --leve -- bash tools/wing-perks/natural-probe.sh "$JAR" "$LAB" "$MODS"
```

LAB deve conter runtime/classpath.txt com caminhos relativos a runtime e .fabric/remappedJars do Fabric Loader 0.20.1. MODS deve ter uma cópia de cada dependência. Para incluir o observador, passar os caminhos absolutos de Spawn Alerts 1.14.0 e Ember Text API 2.5.0 como argumentos 4 e 5. O teste usa uma pasta temporária, carrega as classes sem inicializá-las e termina antes de abrir um mundo. O perfil com distância mínima de zona 16 e diâmetro 8 raramente oferece posições a dez blocos. Não reduzir a distância nem multiplicar tentativas. Medir a frequência real em mundo de homologação antes de anunciar.

## Evidência e pendências

- Build 1636. Rodar :fabric:test com -I tools/wing-perks/native.gradle e filtros WingTrialTest, NaturalWingTest, NativePositionTest e RegionsTest. Doze testes aprovados. O seletor e o checkRate usam a dependência de desenvolvimento mapeada. O teste de carregamento Fabric do JAR usa o Cobblemon 1.8.4 do perfil de jogo. CheckWingLinks valida as referências remapeadas contra o binário instalado.
- Os testes de caça usam distribuições sintéticas. Os testes de captura, XP, devolução, ovo e colheita cobrem a política e os cálculos, sem reproduzir uma partida completa. Antes de autorizar venda, testar os 15 efeitos em servidor descartável, inclusive a interação com Addons, Cobbreeding, alertas, dois jogadores e reconexão. Não há GO comercial.

- Executar sh tools/wing-perks/check.sh com Java 21. Testa os 15 cálculos, recibos, desativação, veto individual de 15 verificações, troca, revisão obsoleta, arquivo temporário de cursor, intervalo, limites, fronteira, sobreposição e repetição. Não acessa conta.
- AttributeTest usa classes Minecraft mapeadas e bootstrap local, sem mundo. Executar com -ea e o classpath de desenvolvimento 1.21.1. Confere +5% sem acúmulo e retirada em caminhada e mineração. WingServerEffects também calcula os valores de cura e queda. WingTrialTest exercita o adaptador Fabric com atributos reais, servidor, jogador, zonas, recibos e seleção simulados. Não comprova a aplicação dos mixins em uma partida.
- Falta integrar a coleta autoritativa dos vetos, a transação durável de cursor e o despacho por evento. Consumir o cursor uma única vez por UUID e sequência monotônica, inclusive em reconexão e migração. A gravação de teste não equivale a persistência de produção. Para itens, exigir idempotência por transação e inventário disponível. Validar com dois jogadores, cliente antigo, arena e fronteiras reais, desconexão, respawn, revogação, PvP e janela de cura. Não habilitar parcialmente um modelo sem homologar.
- Base da Vitrine já integrada. Este incremento modifica somente o Essentials. Reversão sem migração pelo JAR anterior.

## Complemento de homologação de 26/12/2026

O ensaio do cliente requer o JAR Porto com SHA-256 7e88f4b3e988fff8ffc15849076e6d9821024417c09f613cd88352f90aa593b5. O servidor e o cliente usam diretórios descartáveis e o launcher local em rede privada. Cada execução de game/run.py recebe diretório de evidência novo, JAR do Addons servidor e JAR do Essentials antes das opções abaixo. Usar o mesmo lock exclusivo e codex-minecraft com unshare -Urn nos ensaios, sem outro laboratório em paralelo.

- --edges usa duas contas de protocolo, revoga o recibo SQLite de 14, testa o veto de impacto num alvo privado controlado e envia dois resultados para o ranking do laboratório.
- --encounters usa a conta de protocolo contra Pokémon naturais. O resultado por projétil livre pode não ocorrer. O auxiliar escolhe movimentos de batalha com a IA do Cobblemon. Nenhuma vitória é forçada.
- --porto JAR usa o cliente em Xvfb em duas conexões e registra a seleção e os atributos. Com --lane, dirige o impacto de uma bola consumida em um alvo natural e observa o sorteio do Cobblemon. Com --swim executa apenas as duas travessias da piscina. O observador mantém as teclas de avanço e corrida pressionadas.
- game/verify_edges.py recebe o diretório pai de peaceful, encounters, porto, lane e swim1663, respectivamente revogação, vitória, reconexão, captura e movimento. Compara os últimos 40 registros contínuos de natação de cada percurso. Os registros originais de versões diferentes são complementares e não certificam o inventário integral do servidor.

O 1663 suspende os efeitos na entrada na água e conserva a espera já cumprida de Maré de Coral por até 40 ticks de transição. Ainda exige natação, corrida, nova prova de compra, mesma asa ativa e todos os vetos atuais antes de aplicar. A transição mais longa volta à espera normal.
