# Instalação dos cartões de /warp

Em 21/12/2026 às 22:09 (America/Sao_Paulo), por solicitação explícita do Pedro, o commit `b4a1438c68acb45e0bfc9899170f087c6cbc8a76` foi integrado por fast-forward à `master` e enviado ao GitHub.

Foi instalado no backend BigMonCraft Além das Ruínas o overlay validado do Essentials build 1598. Ele preserva todas as entradas do JAR anterior, substituindo somente `GlobalWarpsMenuDataProvider` e as duas classes de `WarpMenuPresentation`. O nome do JAR instalado foi mantido, com apenas um Essentials no diretório de mods.

- JAR instalado: `mods/bigbangessentials-fabric-1.0.2.6+build.1598.jar`.
- SHA256 instalado: `d07e2336c633878e2baaa3b757cd582d4426fabc1b6956bc0626718e18a7672b`.
- Baseline anterior: `76417e41b630023dfe8595ca179484f22673e0eb676eafd94e64cf074355f7a7`.
- Configuração ativa recebeu 77 entradas em `teleportation.warpSettings.menuEntries`; demais opções preservadas.
- Os dois templates existentes de `warps_menu.yml`, em `config/bigbangessentials/menus/` e `world/serverconfig/bigbangessentials/menus/`, receberam somente título de exibição e lore novos; ações e slots preservados.

Release e registro verificável no servidor: `~/modded/bigmoncraft-ruinas/ops/releases/warp-cards-b4a1438c/installed.json`. Script de instalação, arquivos enviados e backups dos quatro arquivos ficam no mesmo diretório; os backups estão em `rollback/`, mantendo os caminhos relativos originais.

Não houve reinício, parada ou reload. O PID e o instante de início do processo Java foram comparados antes e depois e permaneceram iguais. O JAR novo está instalado em disco para o próximo início do backend; não foi afirmada ativação na JVM que já estava rodando. O teste funcional foi realizado anteriormente no laboratório isolado, conforme `VALIDATION.md`.

Rollback: durante operação autorizada, restaurar os quatro arquivos de `rollback/` nos seus caminhos relativos, sem duplicar JARs. Não alterar `warps.json`, permissões ou dados do mundo. O manifesto contém os hashes anteriores e posteriores para conferência.

## Visibilidade por permissão — atualização às 22:25

Em 21/12/2026 às 22:25 (America/Sao_Paulo), foi instalada a correção `9ac7efd3`, já integrada e enviada à `master`, para ocultar do menu os warps que o jogador não pode usar. A filtragem ocorre antes da paginação e usa as mesmas regras da ação de teleporte. Passaram 19 testes e o ensaio de `/warp` com concessão e revogação no Fabric/LuckPerms; não foram criadas capturas separadas.

Nesta atualização, somente o conteúdo da classe `GlobalWarpsMenuDataProvider` difere do JAR anteriormente instalado. As demais classes, recursos, configurações e permissões de produção foram preservados. SHA256 instalado: `8af58e1c04bb833e3a3a37998b42b13f7387c561620b6cbe3c4cf1e95b7465bc`.

Manifesto e backup: `~/modded/bigmoncraft-ruinas/ops/releases/warp-permissions-9ac7efd3/installed.json` e `rollback/`. O backup desta atualização corresponde ao JAR de hash `d07e2336c633878e2baaa3b757cd582d4426fabc1b6956bc0626718e18a7672b`, com os cartões anteriores à filtragem.

Não houve reinício, parada ou reload; PID e instante de início foram iguais antes e depois. A correção está instalada em disco e será carregada no próximo início do backend.
