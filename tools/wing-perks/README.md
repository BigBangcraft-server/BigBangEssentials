# Asas • proposta de integração após 1.0.14

Bases de leitura 3bafd159 (Essentials 1628) e e1c46213 (Addons porto.5). Minecraft 1.21.1 Fabric, Cobblemon 1.8.4F. Todos os modelos custam 50 gemas. Nenhum benefício está ativo ou anunciado. O arquivo test.properties fica fora dos recursos. A simulação só é ligada em memória no teste.

## Catálogo aprovado e limites iniciais de laboratório

O ID é wing_ seguido dos dois dígitos. As pausas propostas são mínimas, por UUID, compartilhadas entre trocas. Zero significa por ação válida, sem repetição do mesmo evento. As porcentagens de retorno de item são sorteios novos e independentes. As demais alteram a base original apenas uma vez.

| ID e modelo | Efeito | Pausa | Risco e integração necessária |
|---|---|---|---|
| 01 Monarca Solar | Exaustão ao correr ×0,90 | 0 | Médio. Isolar deslocamento a pé, excluir ataques, cura e saltos. |
| 02 Dragão de Jade | Probabilidade de spawn natural local ×1,10, raio 10 | 60 s | Alto. Bloqueado até existir tentativa privada antes do sorteio. |
| 03 Véu Fantasma | Espera de pesca comum ×0,95 | 0 | Médio. Só anzol vanilla do dono, uma vez ao lançar, sem pesca Pokémon ou competição. |
| 04 Mariposa do Eclipse | Probabilidade natural de shiny ×1,10, raio 10 | 30 s | Alto. Bloqueado até comprovar causa privada antes do sorteio de shiny. |
| 05 Fada do Orvalho | Cura natural elegível ×1,10, até 1 HP extra por aplicação | 60 s | Médio. Adaptador FoodData, somente cura já permitida, mínimo 18 de comida e 30 s seguros. |
| 06 Ametista Imperial | Velocidade de quebra com picareta ×1,05 | 0 | Médio. Atributo transitório, apenas mineração manual autorizada. Validar também a posição do bloco. |
| 07 Maré de Coral | Velocidade de natação ×1,10 | 0 | Alto. Água segue vedada ao voo. WATER_MOVEMENT_EFFICIENCY não mede velocidade linear. Validar predição no cliente antes de liberar. |
| 08 Fênix de Brasa | 5% de poupar 1 foguete simples consumido ao planar | 60 s | Alto. Excluir cargas explosivas, bestas, consumo grátis e cancelamentos. |
| 09 Geada Boreal | Progresso a pé do ovo em incubação ×1,10 | 0 | Alto. HatchEggEvent.Pre expõe ovo e jogador no fim, falta evento de progresso. Excluir ovos de terceiros, veículos e AFK. |
| 10 Flor de Lótus | 5% de 1 produto extra em colheita madura manual | 30 s | Alto. Uma unidade comum diretamente ao dono, sem sementes, automação, sorte ou drops públicos. |
| 11 Serafim Dourado | Dano acidental de queda ×0,90, redução máxima 2 HP | 30 s | Médio. Adaptador de valor, excluir impulsos e dano provocado. |
| 12 Morcego Rubro | 5% de devolver 1 Poké Bola comum perdida em falha | 60 s | Alto. PokeBallCaptureCalculatedEvent informa lançador e resultado calculado. Exigir consumo final sem devolução prévia. |
| 13 Engrenagem a Vapor | Taxa de captura normal ×1,05 | 30 s | Alto. PokemonCatchRateEvent disponibiliza lançador, alvo e catchRate. Não é probabilidade final. Só tentativa individual exclusiva fora de batalha. |
| 14 Raio Cobalto | Caminhada no chão ×1,05 | 0 | Médio. Atributo transitório, sem corrida, veículo ou voo. |
| 15 Lua Crescente | XP de Pokémon próprio após vitória selvagem solo ×1,05 | 30 s | Alto. ExperienceGainedEvent.Pre expõe origem e quantidade. Se ocorrer durante batalha, exigir confirmação pós-encerramento sem duplicar XP. Sem doces, treino, partilha ou PvP. |

1,05× transforma 1% em 1,05%, enquanto 1,10× resulta em 1,10%. Um shiny hipotético de 1/4096 passa para cerca de 1/3724 nas tentativas elegíveis. Para spawn, só aplicar se houver probabilidade local real antes do sorteio. Nunca alterar agendamento global, distância mínima, pesos de todas as espécies, lotação ou taxa global. Sem candidatos válidos em dez blocos não há bônus. Uma chance já certa não gera outro Pokémon.

## Contrato com vitrine e integrador

GemShopMenu.category e confirm chamam WingBenefits.storefront(id, original). Preview(summary, cooldownSeconds, enabled) vem do servidor e não altera o preço. O provedor está ausente por padrão e todas as prévias retornam enabled=false. Manter a descrição original enquanto não houver certificação. Em homologação mostrar valor, intervalo, limite e restrições antes do débito. Exemplo futuro “Mariposa do Eclipse • shiny natural ×1,10 até 10 blocos • intervalo 30 s • só em área individual”. Um benefício por vez e apenas com a asa equipada. Não exigir protocolo novo para lore vanilla. Preservar WingFrame e o fluxo de compra.

O Addons servidor salva CHOICE, restaura após login e morte e valida o recibo com GemRights. O método novo WingServer.benefitCandidateV1(ServerPlayer) só lê a sessão no thread do servidor. Retorna vazio para sessão ausente, desconexão ou veto. O único caso especial é wing_07 nadando. flightStatus continua bloqueando água. Nunca aceitar um ID declarado pelo cliente. O Essentials deve obter o recibo via GemsApi.wingsAsync, rejeitar timeout, revisão ou conexão obsoleta e revalidar no evento. Não consultar banco por tick.

ActivityGates e FlightZones cobrem CombatTracker, BattleRegistry, Gyms e fila, Eventos, ranked, torneio, torre, raid, Dungeon inclusive presença física, Safári inclusive área protegida, instâncias e regiões. As permissões de voo não bastam para autorizar benefícios. Conferir FTB/BigBangRegions no jogador e alvo, PvP e áreas competitivas, buffs concorrentes e dano recente nos dois sentidos. Reiniciar a janela segura de 30 s ao reconectar ou receber dano. Falha ou ausência de prova veta. Impedir efeitos em regiões protegidas mesmo para membros. Limpar modificadores a cada veto, troca, morte, logout, troca de dimensão e recarga.

## Caçada local

PlayerSpawner.getUuid identifica o gerador. SpawnEvent.getCause/getSpawner permitem inspecionar a origem da entidade. O PlayerSpawnerMixin de FieldTools afeta pesos de incenso, sem criar propriedade exclusiva. ShinyChanceCalculationEvent não fornece por si só causa natural e isolamento. No Safári, Population usa SafariInstances.spawn com sessão própria, ledger, limites e sorteio independente. Não tocar nesse fluxo.

A extensão precisa correlacionar uma tentativa original e natural ao UUID e à revisão da sessão antes do sorteio. Exigir mundo igual, distância euclidiana ao quadrado ≤100, área permitida, somente o titular dentro do raio, interação e visibilidade privadas durante toda a vida da entidade e cap original livre. Sobreposição sempre veta. Nenhum tick, escolha por proximidade, rerrolagem, comando, isca ou spawn adicional. Sem essa garantia os dois efeitos ficam indisponíveis. Alternativa para avaliação futura seria ampliar em 10% o radar pessoal e emitir alerta privado de shiny já visível.

## Evidência e pendências

- Executar sh tools/wing-perks/check.sh com Java 21. Testa os 15 cálculos, recibos, desativação, veto individual de 15 verificações, troca, revisão obsoleta, arquivo temporário de cursor, intervalo, limites, fronteira, sobreposição e repetição. Não acessa conta.
- AttributeTest usa classes Minecraft mapeadas e bootstrap local, sem mundo. Executar com -ea e o classpath de desenvolvimento 1.21.1. Confere +5% sem acúmulo e retirada em caminhada e mineração. WingServerEffects também calcula os valores de cura e queda. Não há registro de callbacks.
- Falta integrar a coleta autoritativa dos vetos, a transação durável de cursor e o despacho por evento. Consumir o cursor uma única vez por UUID e sequência monotônica, inclusive em reconexão e migração. A gravação de teste não equivale a persistência de produção. Para itens, exigir idempotência por transação e inventário disponível. Validar com dois jogadores, cliente antigo, arena e fronteiras reais, desconexão, respawn, revogação, PvP e janela de cura. Não habilitar parcialmente um modelo sem homologar.
- Integração em commits separados sobre os candidatos. As branches principais locais não contêm ambos os candidatos. Incorporar pelo integrador após conciliar o rollout e a vitrine. Reversão por omissão dos commits, sem migração.
