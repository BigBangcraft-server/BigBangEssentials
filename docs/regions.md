# Regras de região no Fabric 1.21.1

O módulo `regions` do BigBangEssentials cria `world/serverconfig/bigbangessentials/regions.yml` com `regions: []` no primeiro início. Nenhum terreno recebe regras por padrão. O arquivo pertence ao mundo. Não é preciso instalar BigBangRegions ou o protótipo BigMonCraft Spawn.

Desde a build 1619 é possível usar o [filtro nativo por conexão](regions-native.md) sem atualizar o cliente. Ative `nativeCollision: true` na região junto com `noPush: true`. O padrão é desligado. Equipes mistas e o intervalo de entrega dos pacotes limitam essa opção.

## Preparar uma região

1. Para o spawn, confira no servidor a equipe administrativa pelo campo `ftbteams:display_name` em `world/ftbteams/server/<UUID>.snbt`. Verifique os chunks em `world/ftbchunks/<UUID>.snbt`. Use o UUID do arquivo, mesmo se a equipe mudar de nome. Equipes de jogadores e parties são recusadas. O módulo não altera equipes ou claims.
2. Copie o exemplo para o arquivo do mundo. Substitua o UUID ilustrativo pelo da equipe correta e ative apenas as entradas desejadas. O exemplo está desativado por segurança.
3. Execute `/bbe modules reload regions`. Em seguida, use `/bbe modules debug regions` no local, inclusive nos limites. O diagnóstico informa FTB disponível, dimensão, chunk, região vencedora, suporte do cliente à colisão, regras ativas e número de chunks efetivos por região. Pelo console use `execute in minecraft:overworld positioned 8 80 8 run bbe modules debug regions` ajustando a posição.
4. Para editar, altere apenas o arquivo e recarregue. Para remover, apague a entrada ou defina `enabled: false`. Para desligar tudo, escreva `regions: []` e recarregue. Arquivo removido durante execução, YAML inválido, campos desconhecidos, ID repetido, dimensão ativa desconhecida ou UUID inválido rejeitam a recarga. A versão anterior permanece em memória até a próxima recarga válida. Reiniciar com arquivo inválido inicia sem proteção. Guarde uma cópia válida antes da edição.

```yaml
regions:
  - id: spawn
    enabled: false
    priority: 100
    dimension: minecraft:overworld
    team: "00000000-0000-4000-8000-000000000001"
    noHunger: true
    noPush: true
    noFall: true
  - id: mirante_exemplo
    enabled: false
    priority: 200
    dimension: minecraft:overworld
    chunks: [10, -6, 11, -5]
    noHunger: false
    noPush: false
    noFall: true
```

- `team` sozinho seleciona todos os claims da equipe naquela dimensão. No levantamento de 24/12/2026 a equipe BigMonCraft tinha 2.593 chunks, incluindo os seis do píer e os 14 vizinhos imediatos. Não é preciso outra regra para o píer. Futuras expansões da mesma equipe também entram. Para atender apenas parte dos claims, acrescente `chunks` à mesma entrada. A interseção aplica-se somente onde a equipe possui o claim.
- `chunks` define [minX, minZ, maxX, maxZ] inclusivos em **chunks**, em toda altura. Para converter bloco em chunk, divida por 16 arredondando para baixo. O bloco -1 pertence ao chunk -1. Para selecionar um único chunk use, por exemplo, [10, -6, 10, -6]. Sem `team`, o retângulo é independente do FTB e pode incluir terrenos de terceiros. Use apenas onde essa abrangência for intencional.
- Sem FTB Chunks/Teams, entradas com `team` ficam sem efeito, inclusive quando contêm recorte. As áreas explícitas sem equipe continuam válidas. Claim e unclaim são reconciliados no fim do tick. Após migração manual ou troca de equipe valide o UUID e recarregue. Se a consulta falhar durante uma mudança de claim, os filtros dependentes do FTB são suspensos para evitar proteger um proprietário novo por engano.
- Maior prioridade inteira vence por chunk. Em empate vence a primeira entrada. A entrada vencedora define as três opções por inteiro, inclusive valores falsos. O mirante fictício no exemplo substituiria todas as regras do spawn onde se sobrepõem. Máximo de 128 entradas, 65.536 chunks efetivos e 65.536 por retângulo. IDs únicos com 1 a 48 caracteres entre letras minúsculas, dígitos, hífen e sublinhado.
- `noHunger` impede custos de movimento e regeneração, preserva exaustão pendente e permite comer. Fome já zerada ainda pode provocar dano. `noFall` cancela apenas minecraft:fall no ponto de impacto. `noPush` suprime contato de jogador com jogador se qualquer um estiver em chunk protegido. Mobs, ataques, água e outros danos conservam suas regras.
- Na pesca, a mesma opção `noPush: true` faz a boia ignorar jogadores se o pescador ou o alvo estiver na área protegida. A linha pode alcançar a água. Se um deles entrar com uma fisgada entre jogadores já existente, o servidor encerra a linha no próximo tick ou na recolhida, o que ocorrer primeiro. Sair da área não restaura a linha encerrada. Com ambos fora, vale a pesca normal. A regra usa a posição dos jogadores, não os chunks atravessados pela linha.
- A proteção da vara funciona no servidor sem Addons e independe de `nativeCollision`. Vale também para regiões existentes após instalar o JAR e reiniciar. Não exige nova chave. A recarga de `regions` atualiza a regra inclusive para linhas lançadas. A pesca AFK, as mordidas, os itens e as fisgadas de mobs continuam com as regras anteriores.
- A recarga global `/bbe reload` também chama o módulo. A recarga isolada é preferível ao editar somente regiões. Administradores jogadores precisam de `bigbangessentials.use` e de `bigbangessentials.reload` ou `bigbangessentials.admin.reload`. Console requer nível 2. As mudanças de arquivo não exigem reinício. Instalação de JARs e alteração de dependências exigem reinício.

## Compatibilidade e migração

O Essentials Fabric decide as regras. O Addons atualizado recebe apenas a lista efetiva de chunks sem empurrão por dimensão pelo canal opcional `bigminecraftaddons:regions/no_push_v1`. O servidor envia o estado no login e em cada mudança de colisão, incluindo lista vazia ao desativar. O Addons limpa o estado ao desconectar. Um cliente atualizado funciona com servidor antigo. Sem o filtro nativo, clientes anteriores podem entrar e usam fome e queda normalmente, mas podem ser realmente deslocados. Para liberar a proteção completa distribua o Addons junto da próxima atualização do pack. Não instale o protótipo paralelo. Para reverter desative as regras e recarregue antes de restaurar os JARs anteriores.

Na prova com dois clientes Fabric sem o filtro, só o servidor cancelava o impulso. A posição aceita pelo próprio servidor mudou em até 0,42 bloco dentro e 0,49 na borda, mesmo com jogadores imóveis. A previsão local é enviada como movimento. O controle nativo `collisionRule never` parou o deslocamento, mas também bloqueou um porco e seguiu ativo fora. Com `always`, o mesmo porco deslocou o jogador 0,61 bloco. Para equipes distintas, `pushOwnTeam` permitiu o empurrão na borda e `pushOtherTeams` bloqueou o contato entre não aliados, categoria que também inclui mobs sem equipe.

O cliente usa uma única equipe por entrada do scoreboard. O pacote vanilla de equipe chama `Scoreboard.addPlayerToTeam`, que remove a associação anterior. Transferir membros já associados para equipes simuladas por pacotes também substituiria a associação vista pelo TAB, cores e prefixos. Editar a regra da equipe existente afeta outros integrantes. Corrigir a posição depois do impulso não distingue movimento voluntário, correnteza e outras fontes de velocidade. O filtro do Addons evita essas interferências.

## Compilação

No Essentials use Java 21 e `./gradlew --no-configuration-cache :fabric:remapJar :fabric:test`. A compilação usa as APIs de FTB Chunks 2101.1.25, Teams 2101.1.12 e Library 2101.1.41. Para trabalhar offline, indique `-PftbMods=/diretorio/dos/jars` com os três JARs Fabric originais. Não são incluídos no Essentials. Se optar pelo filtro local, compile o Addons com o wrapper do projeto e incorpore o commit no próximo build integrado do pack.

## Validação de laboratório em 24/12/2026

- Essentials Fabric 1.0.2.6-regions+build.1618 sobre 0e9a8023, com a correção da loja de de5e44e9. Addons 0.8.9+regions.1, commit 455a998. Builds de integração separados das entregas 1614/1615. Quatro testes de regiões e 197 testes do Addons passaram.
- Inicialização dedicada com e sem FTB, área manual independente preservada. Na ausência de FTB o seletor por equipe teve zero chunks. Com FTB, o comando de unclaim retirou o chunk e o claim restaurou a seleção sem reload. Nos dois casos um booleano inválido foi rejeitado mantendo o estado anterior.
- Dois clientes Fabric 1.21.1 descartáveis em Xvfb com Cobblemon, Addons e FTB. Servidor em loopback isolado com Essentials, Addons, BigBangFishing, LuckPerms e FTB. A distância entre os jogadores na borda ficou em 0,25 bloco. Ao recarregar com lista vazia, a distância inicial de 0,30 passou a 0,86. Após restaurar o arquivo ficou em 0,30. Fora chegou a 0,74. O scoreboard manteve o jogador no time de controle. Um jogador sem permissão recebeu recusa no diagnóstico.
- Sob efeito de fome, a barra e a saturação ficaram em 20 e 5 dentro, chegando a 18 e 0 fora. Dano minecraft:fall de 4 bloqueado dentro e aplicado fora. Dano genérico de 2 aplicado dentro. Foram usados comandos de dano e posicionamento. O GameTest do protótipo 5f9b430 cobriu pesca automática, água, morte e reconexão simuladas. Esses fluxos específicos não foram repetidos no pack completo.
- Evidências locais na pasta de trabalho bmc-spawn-claims, arquivos absent.log, ftb.log e full.log. Não houve instalação, publicação ou reinício em produção.
