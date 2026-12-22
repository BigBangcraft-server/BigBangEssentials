# Homologação visual do PokéMarket

Em 21/12/2026, o caminho real `/pokemarket` → Anunciar venda → equipe/PC foi exercitado por teclado e cliques em um cliente Minecraft real. O teste usou mundo, banco e conta offline fictícios novos, sem copiar jogadores ou dados de produção.

## Runtime

Minecraft 1.21.1, Java 21, Fabric Loader 0.20.1, Fabric API 0.116.19, Cobblemon 1.8.4+1.21.1, Kotlin Fabric 1.14.4+kotlin.2.5.0, owo 0.12.15.4+1.21 e LuckPerms 5.4.140. Essentials build.1605 no servidor; Addons 0.8.7-map.2+pokemarket.1 em cliente e servidor.

O modo completo foi impedido pelo limitador local de RAM: 9,2 GiB disponíveis, mínimo de 13 GiB. O laboratório reduzido rodou em `codex-minecraft --leve`, limitado a 4 GiB sem swap, com heaps de 900 MiB no servidor e 1400 MiB no cliente e recuperação periódica de heap. Uma tentativa anterior de conexão expirou sob pressão de memória; a configuração menor permitiu concluir o teste. Spawns naturais ficaram desativados somente no mundo fictício. A rede usou namespace isolado com apenas loopback. A imagem veio de Xvfb privado e renderização Mesa por software em 1024×768, GUI scale 2.

## Evidência funcional

- Rowlet, Scraggy, Vulpix e Geodude apareceram com retratos distintos na equipe e no PC. Dois integrantes adicionais preencheram as vagas da equipe para os quatro seguintes serem guardados no PC.
- Os cartões mostraram nome, nível e `IVs perfeitos: 3/6`; os detalhes mostraram `HP 31 · Atk 0 · Def 31 · SpA 7 · SpD 31 · Spe 18`. Nenhum UUID ficou visível. O zero verdadeiro foi preservado.
- Vulpix foi alterado somente no laboratório para a forma `Alola` (aspecto `alolan`) com shiny=true. O retrato mudou para a forma regional e o detalhe exibiu `Forma: Alola`, `Shiny: Sim`.
- Rowlet Lv.15 da equipe e Rowlet Lv.16 do PC foram selecionados pelos detalhes; Vulpix Alola shiny Lv.18 também foi selecionado diretamente pelo cartão. Cada seleção manteve o UUID correto até a confirmação com preço fictício 10. Todas foram canceladas antes de publicar.
- Voltar da equipe e do PC retornou à seleção de origem; Fechar encerrou o menu. Próxima caixa abriu a segunda caixa vazia e Caixa anterior restaurou os quatro registros da primeira caixa.
- Após desligamento limpo, as oito tabelas `bbe_pokemarket_*` estavam vazias, incluindo listings, transactions, escrow e purchase/trade operations. Nenhuma negociação foi realizada.
- Não foram observados avisos de falha do retrato nem erros de ligação da API nesse fluxo.

As capturas integrais, logs, manifestos de JARs e asserções de UUIDs foram preservados no diretório local `Documentos/Codex/pokemarket-validacao/visual`, junto do relatório `UAT_VISUAL.md`. Nenhuma imagem foi montada ou editada. O mod de inspeção que preencheu IVs e consultou sessões era exclusivo do laboratório e não foi incluído nos candidatos.

## Achado restante e limites

O título do PC usa `{context:pc_box}`, que contém o índice interno zero-based e não é definido na entrada inicial. A interface mostrou `PC — caixa`, depois `PC — caixa 1` na segunda caixa e `PC — caixa 0` ao retornar à primeira. As linhas dos cartões continuaram mostrando Caixa 1 corretamente e a seleção manteve os UUIDs esperados. Esse defeito de rótulo não foi alterado durante a homologação.

O teste valida o fluxo visual e a preparação/cancelamento de seleção em Cobblemon 1.8.4. Não valida o modpack completo, a finalização de transações ou as demais integrações do Essentials nessa versão. Falta de modelo, cliente antigo e dados de IVs ausentes não foram forçados no runtime; a ausência de dados permanece coberta pelos testes unitários. Não houve deploy, reload ou restart em produção. Cliente e servidor de laboratório foram encerrados ao fim.
