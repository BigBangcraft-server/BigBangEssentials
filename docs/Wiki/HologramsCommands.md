# BigBangHolograms — Comandos

## Comandos principais

| Comando | Descrição | Permissão |
|---------|-----------|-----------|
| `/bbholo help [topic]` | Ajuda paginada | `bigbangessentials.holograms.help` |
| `/bbholo list [page]` | Listar hologramas | `bigbangessentials.holograms.list` |
| `/bbholo create <id> [text]` | Criar na posição do jogador | `bigbangessentials.holograms.create` |
| `/bbholo clone <src> <dst> [--here]` | Clonar holograma | `bigbangessentials.holograms.clone` |
| `/bbholo rename <id> <newId>` | Renomear | `bigbangessentials.holograms.rename` |
| `/bbholo delete <id>` | Remover | `bigbangessentials.holograms.delete` |
| `/bbholo info <id>` | Informações detalhadas | `bigbangessentials.holograms.info` |
| `/bbholo enable <id>` | Ativar | `bigbangessentials.holograms.enable` |
| `/bbholo disable <id>` | Desativar | `bigbangessentials.holograms.disable` |
| `/bbholo teleport <id>` | Teleportar até o holograma | `bigbangessentials.holograms.teleport` |
| `/bbholo movehere <id>` | Mover para posição do jogador | `bigbangessentials.holograms.move` |
| `/bbholo move <id> <x> <y> <z>` | Mover para coordenadas | `bigbangessentials.holograms.move` |
| `/bbholo near [radius]` | Hologramas próximos | `bigbangessentials.holograms.list` |
| `/bbholo align <id> <axis> <other>` | Alinhar com outro | `bigbangessentials.holograms.align` |
| `/bbholo facing <id> <mode>` | Billboard mode | `bigbangessentials.holograms.info` |
| `/bbholo permission <id> [perm]` | Permissão para ver | `bigbangessentials.holograms.info` |
| `/bbholo displayrange <id> <blocos>` | Distância de exibição | `bigbangessentials.holograms.info` |
| `/bbholo updaterange <id> <blocos>` | Distância de atualização | `bigbangessentials.holograms.info` |
| `/bbholo updateinterval <id> <ticks>` | Intervalo de update | `bigbangessentials.holograms.update` |

## Conteúdo misto

Uma linha pode usar `#ITEM:minecraft:diamond`, `#BLOCK:minecraft:gold_block`, `#HEAD:Alex` ou `#SMALL_HEAD:Alex`. Para uma textura personalizada, substitua o nome pela propriedade `textures` em Base64. O servidor usa o perfil de quem estiver conectado. Um nome sem perfil disponível pode mostrar a aparência padrão. Um ID desconhecido de item ou bloco mostra uma barreira.

```mcfunction
/bbholo create loja Ofertas
/bbholo line add loja 1 #ITEM:minecraft:diamond
/bbholo line scale loja 1 2 0.7
/bbholo line add loja 1 #BLOCK:minecraft:gold_block
/bbholo line permission loja 1 3 loja.vip
/bbholo page add loja Novidades
/bbholo page permission loja 2 loja.vip
/bbholo page interval loja 100
/bbholo page duration loja 2 60
```

O exemplo usa a página 1 por 100 ticks e a página 2 por 60 ticks. Sem a permissão `loja.vip`, a terceira linha da primeira página e toda a segunda página ficam ocultas. Use `none` para remover uma permissão e duração zero para herdar o intervalo geral. O intervalo geral zero desliga a rotação. A navegação manual pula páginas indisponíveis.

O texto simples usa uma única entidade virtual por página. Páginas mistas ou com ajustes individuais usam uma entidade por linha visível. A altura reserva espaço para a próxima linha. Ajuste a altura quando aumentar a escala.

## Comandos de linha

| Comando | Descrição |
|---------|-----------|
| `/bbholo line list <id> [page]` | Listar linhas |
| `/bbholo line add <id> [page] <conteúdo>` | Adicionar linha |
| `/bbholo line insert <id> [page] <índice> <conteúdo>` | Inserir linha |
| `/bbholo line set <id> [page] <índice> <conteúdo>` | Substituir linha |
| `/bbholo line remove <id> [page] <índice>` | Remover linha |
| `/bbholo line clone <id> [page] <índice>` | Clonar linha |
| `/bbholo line move <id> [page] <de> <para>` | Mover linha |
| `/bbholo line swap <id> [page] <l1> <l2>` | Trocar duas linhas |
| `/bbholo line clear <id> [page]` | Limpar página |
| `/bbholo line height <id> [page] <idx> <valor>` | Altura da linha |
| `/bbholo line offset <id> [page] <idx> <x> <y> <z>` | Offset |
| `/bbholo line scale <id> [page] <idx> <valor>` | Escala |
| `/bbholo line facing <id> [page] <idx> <mode>` | Facing |
| `/bbholo line permission <id> [page] <idx> [perm]` | Permissão |
| `/bbholo line flag add <id> [page] <idx> <flag>` | Flag |
| `/bbholo line flag remove <id> [page] <idx> <flag>` | Remover flag |

## Comandos de página

| Comando | Descrição |
|---------|-----------|
| `/bbholo page list <id>` | Listar páginas |
| `/bbholo page add <id> [text]` | Adicionar página |
| `/bbholo page insert <id> <índice>` | Inserir página |
| `/bbholo page clone <id> <src> <dst>` | Clonar página |
| `/bbholo page remove <id> <índice>` | Remover página |
| `/bbholo page swap <id> <p1> <p2>` | Trocar páginas |
| `/bbholo page switch <id> <page> [player]` | Trocar para página |
| `/bbholo page default <id> <page>` | Página padrão |
| `/bbholo page next <id> [player]` | Próxima página |
| `/bbholo page previous <id> [player]` | Página anterior |
| `/bbholo page rotation <id> <on/off>` | Rotação automática |
| `/bbholo page interval <id> <ticks>` | Intervalo global |
| `/bbholo page permission <id> <page> <permissão ou none>` | Restringir página |
| `/bbholo page duration <id> <page> <ticks>` | Duração por página |

## Comandos de ação

| Comando | Descrição |
|---------|-----------|
| `/bbholo action list <id> <page>` | Listar ações |
| `/bbholo action add <id> <page> <trigger> <tipo> <payload>` | Adicionar ação |
| `/bbholo action remove <id> <page> <trigger> <índice>` | Remover ação |
| `/bbholo action clear <id> <page> [trigger]` | Limpar ações |

## Comandos de visibilidade

| Comando | Descrição |
|---------|-----------|
| `/bbholo visibility info <id>` | Info de visibilidade |
| `/bbholo visibility show <id> <player>` | Mostrar para jogador |
| `/bbholo visibility hide <id> <player>` | Esconder de jogador |
| `/bbholo visibility reset <id> <player>` | Resetar visibilidade |
| `/bbholo visibility permission <id> [perm]` | Permissão de visibilidade |

## Comandos administrativos

| Comando | Descrição | Permissão |
|---------|-----------|-----------|
| `/bbholo stats` | Estatísticas | `bigbangessentials.holograms.stats` |
| `/bbholo diagnostics [id]` | Diagnóstico | `bigbangessentials.holograms.diagnostics` |
| `/bbholo viewers <id>` | Viewers do holograma | `bigbangessentials.holograms.diagnostics` |
| `/bbholo save [id/all]` | Salvar | `bigbangessentials.holograms.save` |
| `/bbholo reload` | Recarregar | `bigbangessentials.holograms.reload` |
| `/bbholo reconcile` | Reconciliar | `bigbangessentials.holograms.reconcile` |
| `/bbholo export <id>` | Exportar | `bigbangessentials.holograms.export` |
| `/bbholo import <file>` | Importar | `bigbangessentials.holograms.import` |

## Flags disponíveis

- `DISABLE_UPDATING` — desativa atualizações
- `DISABLE_PLACEHOLDERS` — desativa placeholders
- `DISABLE_ANIMATIONS` — desativa animações
- `DISABLE_ACTIONS` — desativa ações
- `DISABLE_SHADOW` — remove sombra do texto
- `STATIC_CONTENT` — conteúdo nunca atualiza
- `MANUAL_VISIBILITY` — apenas visibilidade manual
- `IGNORE_SPECTATORS` — ignora espectadores

## Triggers de ação

- `LEFT_CLICK`
- `RIGHT_CLICK`
- `SHIFT_LEFT_CLICK`
- `SHIFT_RIGHT_CLICK`

## Tipos de ação

- `PLAYER_COMMAND` — comando como jogador
- `CONSOLE_COMMAND` — comando como console
- `MESSAGE` — mensagem no chat
- `BROADCAST` — broadcast
- `TELEPORT` — `x y z [world]`
- `SOUND` — `sound [volume] [pitch]`
- `NEXT_PAGE` — próxima página
- `PREVIOUS_PAGE` — página anterior
- `SET_PAGE` — página específica
- `OPEN_MENU` — abre um menu registrado no MenuSystem

## Editor e posição

Use `/bbholo editor .nearest` para selecionar o holograma mais próximo na mesma dimensão, até 32 blocos. O menu oferece ajustes de altura, centralização, luz, contorno e sombra, além de atalhos para as primeiras nove linhas da página 1. Cada botão executa um comando com as permissões do jogador. A seleção vale até a desconexão ou até outra seleção.

```mcfunction
/bbholo select loja
/bbholo center .selected
/bbholo moveup .selected 0.25
/bbholo movedown .selected 0.1
/bbholo shift .selected 1 0 -2
/bbholo line edit .selected 1 2
```

Clique na mensagem de edição para preencher o chat. Também é possível completar o texto com Tab em `/bbholo line set loja 1 2 `. Os números de página e linha começam em 1. Coloque IDs completos entre aspas nos argumentos de ID, como `"bigbangessentials:admin/loja"`.

## Objetos, ações e condições

```mcfunction
/bbholo create vitrine Produtos
/bbholo line add vitrine 1 #ITEM:minecraft:diamond
/bbholo line sethand vitrine 1 2
/bbholo line add vitrine 1 #BLOCK:minecraft:oak_stairs
/bbholo line blockstate vitrine 1 3 facing=east,half=top
/bbholo line action vitrine 1 2 right_click open_menu loja
/bbholo line action vitrine 1 2 shift_left_click message Oferta especial
/bbholo line condition vitrine 1 2 loja.vip
/bbholo line condition vitrine 1 3 score:progresso:5
```

`sethand` copia os dados do item na mão principal sem consumi-lo. Use `blockstate ... reset` para restaurar o estado padrão. O exemplo pressupõe um menu chamado `loja` e um placar chamado `progresso`. A terceira linha aparece a partir de cinco pontos. Use `!loja.vip` para quem não tem a permissão e `none` para limpar a condição. A permissão própria da linha continua valendo.

Apenas linhas com ações próprias ou de página recebem áreas clicáveis. O servidor verifica alcance de seis blocos, dimensão, página e permissões. O intervalo padrão entre cliques é de dez ticks por jogador e holograma. Use `/bbholo line action vitrine 1 2 clear` para remover as ações da linha. A ação de console exige administrador na configuração.

## Aparência

Todos os exemplos usam `vitrine` como ID. A escala por eixo multiplica a escala da linha. A animação atua sobre objetos.

| Comando | Efeito |
|---|---|
| `/bbholo brightness vitrine 15 10` | Luz de bloco e céu de 0 a 15. Use `auto` para luz ambiente |
| `/bbholo glow vitrine #ffcc00` | Contorno em RGB, nome de cor ou `off` |
| `/bbholo alignment vitrine left` | Texto à esquerda, ao centro ou à direita com `left`, `center`, `right` |
| `/bbholo rotation vitrine 0 45 0` | Ângulos X, Y e Z em graus |
| `/bbholo scale vitrine 1.2 1 1` | Escala de 0,05 a 10 por eixo ou valor único |
| `/bbholo interpolate vitrine 2` | Duração da interpolação em ticks |
| `/bbholo animation vitrine spin 80` | Ciclo em ticks com `spin`, `float`, `pulse` ou `off` |
| `/bbholo background vitrine #80000000` | Cor AARRGGBB, RRGGBB ou `transparent` |
| `/bbholo opacity vitrine 220` | Opacidade de texto de 0 a 255 |
| `/bbholo width vitrine 180` | Largura de quebra em pixels |
| `/bbholo shadow vitrine on` | Sombra do texto, `on` ou `off` |
| `/bbholo seethrough vitrine off` | Visibilidade através de blocos, `on` ou `off` |

## Fontes de dados e eventos

```mcfunction
/bbholo create placar Mais ricos
/bbholo ranking placar money
/bbholo create evento Próximo torneio
/bbholo countdown evento 3600
/bbholo link vitrine vendedor
/bbholo file vitrine avisos
```

O vínculo acompanha o NPC `vendedor` e oculta o holograma se ele ficar indisponível. Use `/bbholo unlink vitrine` para desvincular. A contagem aceita segundos ou data ISO com fuso como `2027-01-02T18:00:00Z`. O prazo fica salvo e o texto muda para “Encerrado” ao final.

Crie `world/serverconfig/bigbangessentials/hologram-library/text/avisos.txt` em UTF-8 com até 64 KiB. Arquivos e rankings acrescentam linhas à primeira página até o limite configurado, oito linhas por padrão incluindo o título. Os arquivos são relidos a cada cinco segundos a 20 TPS enquanto houver público. Use `file vitrine off` e `ranking placar off` para remover as fontes.

| Argumento de `ranking` | Origem |
|---|---|
| `money` | Saldos com as exclusões do Baltop |
| `sales` | Receita líquida das vendas concluídas no PokeMarket |
| `jobs:miner` | Nível e desempate por XP da profissão indicada |
| `score:progresso` | Objetivo de placar escolhido |
| `fishing` | Objetivo `bbe_fishing` |
| `captures` | Objetivo `bbe_captures`, alimentado pelas capturas recebidas pela integração Cobblemon de Jobs |
| `gyms` e `tournaments` | Objetivos `bbe_gyms` e `bbe_tournaments` ou dados publicados por integrações |

Crie somente os objetivos que desejar usar. A contagem inicia com os eventos recebidos após a configuração. Ginásios e torneios precisam de uma integração que registre os resultados.

```mcfunction
/scoreboard objectives add bbe_fishing minecraft.custom:minecraft.fish_caught
/scoreboard objectives add bbe_captures dummy
/scoreboard objectives add bbe_gyms dummy
/scoreboard objectives add bbe_tournaments dummy
```

## Biblioteca, modelos e restauração

A pasta `world/serverconfig/bigbangessentials/hologram-library/` contém `backups`, `templates`, `exports` e `text`. Use nomes simples sem extensão. Os arquivos existentes são preservados. Para exportar outra versão, escolha outro nome.

```mcfunction
/bbholo template save vitrine expositor
/bbholo template list
/bbholo template apply expositor vitrine2
/bbholo export vitrine loja_de_itens
/bbholo import loja_de_itens vitrine3
/bbholo backup create
/bbholo backup list
/bbholo backup restore NOME
/bbholo backup restore NOME confirmar
```

O modelo cria uma cópia na posição do jogador sem vínculo de NPC. A importação preserva a posição exportada. Ambas exigem um ID livre. Use itens compatíveis com a versão do Minecraft de destino.

A prévia informa quantas definições serão aplicadas e quantas serão removidas. A confirmação salva uma cópia do estado atual e substitui o conjunto de hologramas administrativos persistentes. Crates, hologramas dos NPCs e definições temporárias ficam de fora. O comando de backup, os modelos, os vínculos de NPC e os arquivos de texto exigem administrador.
