# Seleção da equipe e PC: validação e candidato local

## Causa observada

Inspeção somente leitura por `ssh brainiac` em `~/modded/bigmoncraft-ruinas`:

- `logs/latest.log` registra Essentials `1.0.2.6+build.1598`, Addons `0.8.7-map.2`, Cobblemon `1.8.4+1.21.1` e `[PokeMarket] initialized`.
- O diretório de trabalho do processo Java ativo é o backend solicitado. O preset embarcado no JAR 1598 já diz “equipe” e não mostra UUID. Portanto não é simplesmente ausência do commit f484b68b no Essentials.
- Os YAMLs persistidos ainda dizem “party”/UUID. SHA-256 party: `5a23ed7064b389e299e1cf3a03f1a8eea87cf2d94424c60c36d6d30639252767`; PC: `3e2e595c2191e1cf1b697074592be54d07851208c48243e45d8c87543fc2be9a`. São exatamente os presets oficiais de f484b68b^, não customizações: os hashes são reproduzíveis com `git show f484b68b^:common/src/main/resources/default-config/bigbangessentials/menus/pokemarket_party.yml | sha256sum` (e PC).
- A tabela de hashes da migração anterior não incluía esses presets schema 2. A rotina preservava os arquivos existentes, mantendo o texto antigo.
- O ServiceScreen do JAR Addons instalado no servidor não contém `pokemonIdentity`/`bma_pokemon_species`. O código local contém esse renderer desde 61d01c8. A instância local **BigMonCraft - Além das Ruínas** tem `mods/big-minecraft-addons-0.8.6.jar`; seu `logs/latest.log` registra 0.8.6 e Cobblemon 1.8.4, e a classe ServiceScreen desse JAR também não contém o renderer. Isso confirma divergência de artefatos, além do YAML. Não foi possível vincular o print privado a um processo cliente específico.

## Comportamento do candidato

| Parte | Instalação observada | Candidato |
| --- | --- | --- |
| Nome | Rowlet Lv.10 | Rowlet Lv.10 |
| Cartão | Cabeça genérica, UUID | Retrato Cobblemon, IVs perfeitos: 3/6 |
| Informações (+) | UUID e resumo | HP 31 · Atk 0 · Def 31 · SpA 7 · SpD 31 · Spe 18 (dados fictícios) |
| Dados ausentes | Sem distinção visual definida | IVs perfeitos: indisponíveis; cada IV ausente é ? |
| Sem renderer compatível | Cabeça genérica | Item vanilla de papel; texto e cliques permanecem |
| Falha ao desenhar modelo | — | Poké Bola do fallback já existente no Addons |
| Forma/shiny | Não usados pelo renderer instalado | Metadados bma_pokemon_* e aspectos Cobblemon |
| Navegação | Voltar/Fechar | Mesmos slots e ações |

Esta tabela compara o contrato e os templates; não é captura de uma execução nova do cliente. O renderer usa `PhonePokemonPortrait` existente, sem baixar texturas, criar modelos paralelos ou modificar /warp e avisos da Jornada. O fallback de item vanilla também permite validar os templates sem registros de itens Cobblemon no teste unitário.

Os seis IVs ficam no lore inteiro, visível no detalhe (+). O cartão dá prioridade ao resumo. Não se usa o UUID como texto visível, mas ele continua nos parâmetros internos de seleção. Serviços de compra, venda, permissões, escrow e transações não foram alterados.

## Migração

Os dois hashes oficiais observados são reconhecidos e recebem o novo preset com backup. Arquivos customizados recebem apenas substituições exatas no bloco dynamic-item-template: remove a linha oficial de UUID, troca o resumo de IVs, acrescenta o detalhe de IVs e muda a cabeça oficial para papel. Outras linhas, ações, slots, botões e comentários são preservados. Templates com outro formato ou frases customizadas podem exigir mesclar esses campos manualmente. A atualização é idempotente; não depende de apagar a pasta nem reaplicar os demais menus. Os backups usam `.bak-<epoch>`.

## Verificação reproduzível

Java 21, dependências locais:

```sh
./gradlew :common:test --tests '*pokemarket*' --tests '*NeoForgeMenuRendererTest' :common:pokeMarketSelectionTest :fabric:remapJar --offline --console=plain
```

O teste normal continua sem Cobblemon, validando também a inicialização opcional. `pokeMarketSelectionTest` usa um classpath isolado com a API Cobblemon e exercita a ação real `pokemarket_source_open` para equipe e PC e os dois provedores com referências fictícias Rowlet, Scraggy, Vulpix e Geodude. Não acessa banco de dados nem jogadores reais. Os IVs conhecidos, zeros e ausentes são testados separadamente no formatador. Os metadados de forma alolan/shiny são verificados no renderer de itens. A migração é testada com os dois arquivos oficiais observados e com personalização de botão/comentário, incluindo segunda execução sem alteração.

No Addons: `./gradlew build --offline --console=plain`, 177 testes. O candidato recompila c6cf056 com versão distinta `0.8.7-map.2+pokemarket.1`; não há alteração funcional do renderer do Addons.

Homologação visual posterior: o cliente real percorreu `/pokemarket` → venda → equipe e PC em laboratório reduzido com Cobblemon 1.8.4, Addons candidato nas duas pontas e Essentials build.1605. Foram confirmados retratos, resumo e seis IVs, ausência de UUID visível, Vulpix Alola shiny e a identidade interna de três seleções até confirmação/cancelamento. Voltar, Fechar e troca de caixa foram exercitados. As oito tabelas do PokéMarket terminaram vazias. Consulte [o registro de homologação](VISUAL_VALIDATION.md).

Limites restantes: não foi executado o modpack completo nem foram homologadas as transações financeiras do Essentials inteiro em Cobblemon 1.8.4. Modelo ausente/cliente antigo não foram forçados no runtime. O título do PC ainda mostra índice interno (vazio/0/1); os registros e UUIDs selecionados estavam corretos. Nenhuma alteração de produção foi feita por esta correção; a instalação local do Addons no CurseForge foi feita separadamente por solicitação do usuário.

## Instalação após aprovação

1. Em homologação nova, usar Fabric 1.21.1/Java 21, Cobblemon 1.8.4 e as dependências da versão Addons. Não copiar dados de jogadores de produção. Colocar apenas um JAR de cada mod e conferir SHA-256.
2. Instalar o Essentials candidato no servidor de homologação e o Addons candidato em cliente/servidor. Manter os YAMLs existentes para testar a migração; conferir os backups. Não usar pacote geral de configuração, que apagaria customizações não relacionadas.
3. Com conta fictícia e Pokémon gerados apenas nesse mundo, abrir pela mesma entrada de /pokemarket. Conferir venda → equipe e PC, forma normal/alolan e shiny, caixa seguinte/anterior, botão (+), Voltar e Fechar. Encerrar antes de publicar ou negociar. Testar sem modelo/identidade e sem renderer atualizado para observar fallback.
4. Somente após homologação e aprovação explícita, repetir a instalação em produção numa janela de manutenção. Não foi feito reload, restart, upload, publicação nem alteração em produção nesta tarefa.

Rollback: guardar os JARs anteriores das duas pontas e a pasta `config/bigbangessentials/menus`. Restaurar os JARs e os YAMLs dos backups `.bak-<epoch>` correspondentes; iniciar somente na janela aprovada. Nenhuma migração de banco foi adicionada por esta correção.
