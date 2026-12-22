# Cartões de /warp

O servidor BigBangEssentials monta os itens em `GlobalWarpsMenuDataProvider`; o cliente BigMinecraftAddons mostra esses mesmos itens em `ServiceScreen` pelo protocolo `service_v1`. Não há protocolo novo nem atualização de cliente. A moldura, Rede, Fechar, +, paginação, ordem e autorização continuam nas implementações existentes.

Configuração: mescle `teleportation.warpSettings.menuEntries` de `bigmoncraft-menu-entries.json` no arquivo de configuração ativo do Essentials (config.json ou arquivo de teleportação quando a configuração estiver dividida). **Não substitua a configuração inteira pelo exemplo.** A chave de cada entrada deve ser o ID exato já existente do comando. `icon`, `title` e `description` são opcionais e independentes. `dimension` também é opcional; `{warp_world_display}` expõe Mundo principal, Nether, O End ou Outra dimensão para templates que precisem desse detalhe. Fora do mundo principal, o nome amigável é acrescentado à descrição automaticamente; `dimension` permite nomear uma dimensão personalizada sem expor seu ID técnico.

Sem configuração: bússola, nome com inicial maiúscula e separadores legíveis, `Destino do servidor.`. Ícones ausentes, desconhecidos e ar usam a bússola. O fallback não deduz a função do destino pela dimensão. As entradas não criam nem renomeiam warps. `warp_name` e `warp_id` continuam sendo o identificador do comando; `warp_display_name` é apenas visual. Configuração usa o cache e o mecanismo de reload existentes do Essentials.

O exemplo cobre os nomes lidos do backend sem coordenadas. Banco, Centro Pokémon, Contratos, Laboratório, Dungeon e Lojas usam as definições da jornada/guia do Addons; destinos obscuros mantêm descrição neutra. Planta não foi chamado de Plantação: não há um warp `plantacao` no backend consultado. Os ícones são itens vanilla. Textos configurados são de administrador e seguem a formatação do template do Essentials.

## Instalação e atualização

A instalação de 21/12/2026, sem reinício, está registrada em `DEPLOYMENT.md`. Para futuras atualizações:

1. Em manutenção autorizada, faça backup do JAR Essentials atual, da configuração ativa e de `config/bigbangessentials/menus/warps_menu.yml`.
2. Integre o commit desta branch à baseline atual de release antes de recompilar, preservando mudanças concorrentes. O JAR completo de desenvolvimento é evidência de compilação, não substituto automático do JAR em produção. Uma variante local baseada no JAR 1598 conserva as demais entradas e serve para ensaio/revisão.
3. Instale somente um JAR Essentials da release validada; mantenha o Addons existente. Mescle as entradas de apresentação do exemplo.
4. No `warps_menu.yml` existente, altere **somente** `dynamic-item-template.item.display-name` para `<yellow>{warp_display_name}` e o lore para uma linha `<gray>{warp_description}`. Mantenha `material-id: "{warp_icon}"` e todas as actions, params, slots, páginas e condições existentes. O YAML deste checkout mostra o resultado padrão.
5. Reinicie/recarregue apenas durante a janela autorizada, reabra `/warp` e valide como jogador comum. O YAML existente não é sobrescrito automaticamente pela atualização do JAR.

## Rollback

Restaure o JAR e o YAML salvos e remova apenas `menuEntries` da configuração (ou restaure seu backup). Não altere `warps.json`, permissões ou o mundo. Reabra o menu após a ativação autorizada. Os dados de teleporte não são migrados por esta mudança.

## Reproduzir o ensaio

`tools/bigmoncraft/ensaio_warp_local.py --lab CAMINHO_ISOLADO` exige namespace de rede contendo somente `lo`, runtime Fabric 1.21.1 em `runtime/` com `classpath.txt` relativo ao laboratório, e JARs de teste em `mods/`. Use `unshare --user --map-root-user --net sh -c 'ip link set lo up && exec python3 -u tools/bigmoncraft/ensaio_warp_local.py --lab CAMINHO_ISOLADO'` com terminal interativo. O cliente usa as bibliotecas/assets existentes do CurseForge, sempre com gameDir separado em `CAMINHO_ISOLADO/client`; não usa contas autenticadas. Copie para o cliente apenas Fabric API, Kotlin, Cobblemon 1.8.4, owo e o Addons compatível instalado na instância. O servidor precisa também do Essentials sob teste e LuckPerms com suas bibliotecas locais. Não copie mundo, contas ou configuração de produção.

O ensaio gera fixtures novas e permissões do jogador fictício BmcVipLab, configura metadados, inicia Xvfb próprio e aceita `chat /warp`, `click X Y`, `key Escape`, `shot arquivo.png`, `console data get entity BmcVipLab Pos` e `quit`. Use `/warp` sem argumentos; não abra o menu por um comando alternativo. Para negar um destino: `console lp group default permission set bigbangessentials.warps.* false`. Para restaurar: mesmo comando com `true`. `quit` encerra somente os processos desse laboratório. A fixture usa arquivos e mundo novos, sem dados de jogador real.

Para gerar a variante de release preservando a baseline revisada, use `tools/bigmoncraft/prepare_warp_cards_overlay.py --baseline JAR_1598 --compiled JAR_FABRIC_COMPILADO --out ARQUIVO_NOVO`. O script exige SHA256 exato da baseline revisada e verifica que todas as demais entradas do JAR são idênticas. A configuração e o YAML ainda precisam ser mesclados conforme acima; o overlay não modifica arquivos vivos.
