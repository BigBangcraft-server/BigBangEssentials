# Benefícios de asas em servidor multiplayer

O servidor dedicado lê a lista de IDs na inicialização. Ausente ou vazia deixa todos os efeitos desligados. Não há recarga por /reload. Nenhuma opção altera saldo, preço, propriedade ou posição no ranking. Nenhum cliente adicional é necessário para o canal de asas do Porto. Mudanças de servidor dependem de uma combinação validada com Skills.

## Lista de IDs

Para configurar uma asa individual no ambiente isolado, usar por exemplo `-Dbigbangessentials.wings.enabled=wing_14` antes de -jar. O arquivo game/multiplayer.args contém os 15 IDs aprovados. Uma lista substitui a anterior. Separar por vírgula sem espaços nem duplicatas. IDs inválidos impedem o registro da política. A lista só admite os 15 IDs permanentes do catálogo. A seleção de um ID fora da lista desativa o efeito anterior.

| ID | Efeito | Intervalo mínimo |
|---|---|---|
| wing_01 | Exaustão de corrida em terra −10% | por ação |
| wing_02 | Peso de posição de spawn local ×1,10 | 60 s |
| wing_03 | Espera da pesca comum −5% | por ação |
| wing_04 | Probabilidade de shiny natural ×1,10 | 30 s |
| wing_05 | Cura natural em repouso +10%, até 1 HP extra | 60 s |
| wing_06 | Mineração manual com picareta +5% | por ação |
| wing_07 | Natação em velocidade de corrida +10% | por ação |
| wing_08 | 5% de poupar foguete simples em voo | 60 s |
| wing_09 | Progresso do ovo a pé +10% | por ação |
| wing_10 | 5% de obter uma unidade a mais de colheita madura | 30 s |
| wing_11 | Dano de queda acidental −10%, redução máxima 2 HP | 30 s |
| wing_12 | 5% de devolver Poké Bola comum consumida em falha | 60 s |
| wing_13 | Taxa de captura com Poké Bola comum ×1,05, teto 255 | 30 s |
| wing_14 | Caminhada em terra +5% | por ação |
| wing_15 | XP de vitória individual contra selvagem +5%, truncado | 30 s |

Os limites estão no recurso interno wing-lab.properties. O número de compras não modifica os valores. Somente uma asa por vez. A troca conserva o intervalo pendente e impõe 600 ticks de espera. Login e renascimento impõem 1200 ticks. Nenhum efeito é retroativo.

Desde a aprovação de 26/12 às 18h05, Jade usa 16–32 e Eclipse 16–64 blocos, inclusive. As distâncias são tridimensionais. As opções de inicialização `-Dbigbangessentials.wings.jadeMax=32` e `-Dbigbangessentials.wings.eclipseMax=64` são opcionais. Só aceitam inteiros de 17 até o máximo aprovado de cada asa. Limite inválido impede a política. O mínimo é 16 e o multiplicador continua ×1,10. Jade redistribui peso entre posições da espécie sorteada, levando apenas de posições mais distantes que o máximo e respeitando o limite nativo. Eclipse modifica a probabilidade relativa de um único sorteio. Não equivale a dez pontos percentuais nem garante shiny. A configuração de ensaio antiga permanece separada. O titular precisa ser a causa natural atribuída pelo Cobblemon e estar sozinho em 160 blocos na dimensão. Não criar spawns adicionais ou reaplicar sorteios.

## Compatibilidade e vetos

- Manter as opções trialPlayer, trialWings e naturalBands ausentes no multiplayer. O modo antigo continua separado. Manter bigbangessentials.gems.sales ausente ou false. Uma opção externa real ativa bloqueia o modo. A opção existente bigbangessentials.gems.shop pode permanecer true com saldo já disponível. Os efeitos não exigem abrir a loja nem autorizam pagamentos. Preservar Pix desligado e a revisão de paridade de acesso e das regras comerciais do Minecraft antes de qualquer monetização.
- Exige Addons compatível, bigWingFlight, sobrevivência, equipamento ativo e recibo de débito bem-sucedido do próprio UUID. Os dois leitores de recibos têm fila limitada a 64. A consulta é renovada a cada dois ticks por titular apto, até dez consultas por segundo a 20 TPS. A autorização expira em quatro ticks ou 200 ms desde o envio. Falha, ausência ou sobrecarga bloqueiam concessões. O servidor limpa atributos ao processar a atualização. Medir latência e carga no tamanho de população pretendido antes de abrir em escala.
- O servidor usa Cobblemon 1.8.4+1.21.1 e exige Cobbreeding 2.4.1 se 09 estiver habilitada. Dependências incompatíveis podem bloquear o conjunto. Não usar com BigBangRegions externo. A proteção interna verifica o chunk e oito vizinhos, inclusive FTB Chunks. O Addons revalida identidade, canal, voo, mundo, arena, liga, evento, instância, torneio, ginásio, raid, batalha, Safári, Dungeon e combate. O PvP global pode ficar ligado. Danos interrompem efeitos de vítima e agressor. A tentativa de ataque de jogador interrompe o agressor.
- O contrato atual de ranking recebe Safári, Dungeon e pesca própria. Os dois primeiros são áreas vetadas. O efeito 03 exige classe exata de anzol vanilla. O PortHook ranqueado e outras subclasses ficam fora. Nenhum bloqueio de conta, exclusão de placar ou gravação de pontos é feito pelo módulo. Revisar novos provedores antes de ativar em novos modos competitivos.
- Para integrações do servidor, a tag bbe_no_wing_benefits suspende as concessões do jogador sem mudar sua coleção. WingTrial.hasActiveBenefit(ServerPlayer) informa a elegibilidade na thread do servidor para que outro equipamento possa ceder prioridade. Quando o provedor de chapéus confirma XP ativo, a asa cede prioridade somente para o titular. Nenhum arquivo de chapéu, mochila ou carteira é alterado por essa consulta.
- Para interromper imediatamente no jogador, usar /asas desativar. Para rollback persistente, remover a propriedade enabled ou os IDs afetados e aplicar no próximo boot coordenado. Não apagar recibos nem desfazer compras. Se a troca for binária, restaurar o par completo de Skills e Essentials anteriormente verificado.

## Verificação focal

Em rede isolada com bloqueio exclusivo do laboratório, game/run.py recebe diretório novo, caminho do Addons servidor, caminho do Essentials e --multi. Os JARs do BigBangFishing e do Safári devem estar ao lado do Addons. O servidor usa mundo descartável, dois clientes de protocolo e banco local. game/verify_multi.py recebe o server.log. Os casos de evento controlado não medem frequências estatísticas nem substituem a compatibilidade do inventário completo.
