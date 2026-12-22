# Validação local

Baseline de código: `2e7e2f58`; branch isolada `codex/warp-destination-cards`.

`./gradlew :common:test --tests '*TeleportMenuIntegrationTest' --tests '*WarpMenuPresentationTest' :fabric:remapJar --offline --no-configuration-cache`: passou, 12 testes, sem falhas. Inclui metadados configurados, fallback, ícone inválido/ar, configuração malformada, dimensão amigável, ordem pelo ID, paginação, ID separado do título e negação de permissão. Os 77 ícones do exemplo têm modelos vanilla no Minecraft 1.21.1 instalado.

Cliente Fabric 1.21.1 real, Xvfb próprio, jogador fictício sem OP, mundo flat novo e rede isolada com somente loopback. Entrada utilizada: `/warp` sem argumentos. Testado Addons 0.8.6 instalado na instância Além das Ruínas, e também 0.8.7-map.2 usado pelo servidor. Servidor de teste final usa overlay do JAR 1598 que troca somente três classes de apresentação; todas as demais entradas foram verificadas como idênticas à baseline.

Conferido visualmente: duas colunas, títulos PT-BR, barco/baú/moeda/cama/vara e outros ícones, descrições curtas sem ID do mundo; fallback de `sem_config` com bússola; rolagem; próxima página com `teste08` a `teste14`, anterior, Rede abrindo a Central e Fechar retornando ao jogo. Escalas reais 1 e 2 e modo automático (nesta janela, equivalente a 2). Não foi testada escala 3 real, indisponível no tamanho fixado de 960×640.

Teleporte pela interface: Banco na primeira rodada e Barco no artefato final. Log final: `Player BmcVipLab teleported to warp 'barco'`, posição `[23.0, -60.0, 20.0]`, o destino definido pela fixture. Na rodada de negação, clicar Barco exibiu `You do not have permission to use the barco warp.` e manteve `[20.0, -60.0, 20.0]`. Também foi repetida a negação com o artefato final. Não houve teleporte em produção.

Limitação: os JARs de cliente disponíveis exibem `›` como ação de teleporte e não o botão `+` do print citado. O clique esquerdo executa teleporte; clique direito nesses JARs não abriu detalhes. Portanto a ação específica de `+` não foi exercitada. Nenhuma classe de cliente, máscara de ações, ação de teleporte, autorização ou protocolo foi modificada. O lore continua não vazio para os clientes que oferecem inspeção pelo `+`.

Os erros de consulta a serviços externos/autenticação são esperados no laboratório sem rede e sem conta autenticada. A validação visual não substitui a revisão do administrador antes de instalar. Não houve publicação, reinício de produção, alteração de arquivos vivos nem cópia de mundo privado.

Artefato final local `deliverables/bigbangessentials-fabric-1.0.2.6+build.1598-warp-cards-final.jar`:
SHA256 `d07e2336c633878e2baaa3b757cd582d4426fabc1b6956bc0626718e18a7672b`.
Baseline 1598 SHA256 `76417e41b630023dfe8595ca179484f22673e0eb676eafd94e64cf074355f7a7`.

Capturas e relatórios XML ficam em `deliverables/`, fora do Git, no checkout isolado. Prévia principal: `warp-installed-client-scale2.png`; fallback: `warp-fallback-navigation.png`; paginação: `warp-page2.png`; escala 1: `warp-actual-scale1.png`.

## Correção de visibilidade por permissão — 21/12/2026

O provider agora aplica as mesmas permissões básicas e individuais da ação `teleport_warp` antes de ordenar, paginar e calcular o total. Warps sem localização válida também não entram no total. A permissão básica não libera todos os destinos quando `perWarpPermission` está habilitada; wildcard, alias básico e configuração sem permissões individuais preservam as regras de teleporte existentes. A checagem ao clicar permanece intacta.

Passaram 19 testes focados (`TeleportMenuIntegrationTest`, `WarpMenuPresentationTest`, `GlobalWarpsVisibilityTest`) e a compilação/remapeamento Fabric. Os sete testes novos cobrem permissão individual, ausência de permissão básica, wildcard, configuração desativada, jogador ausente, totais e páginas filtrados e revogação com clique antigo negado.

Verificação adicional com servidor Fabric real, LuckPerms e cliente de protocolo em rede isolada, sem capturas: `/warp` mostrou somente `barco`; após liberar `caixas`, mostrou `barco` e `caixas`; após revogar `barco`, mostrou somente `caixas`. O cliente recebeu os itens do menu pelo fluxo normal do comando. O laboratório foi encerrado. Este ensaio verifica os itens enviados pelo servidor; não repete a validação visual do renderer do Addons.
