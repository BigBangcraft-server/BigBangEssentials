# Visibilidade e atualização de hologramas

A referência foi o [controlador do FancyHolograms](https://github.com/FancyInnovations/FancyPlugins/blob/6ff6b72caf49c9ff0f8e533e5d770314e1807317/plugins/fancyholograms/src/main/java/com/fancyinnovations/fancyholograms/controller/HologramControllerImpl.java). Ele separa visibilidade, alterações na definição e atualização periódica de texto. O BigBangEssentials mantém o acesso ao mundo, aos jogadores e aos pacotes na thread do servidor e usa ticks como unidade de tempo.

## Trabalho por operação

| Operação | Antes | Agora |
|---|---|---|
| Sincronizar jogador | Busca por chunks, varredura do registro para globais e ordenação completa | Busca por chunks com deslocamento, globais da dimensão e seleção limitada aos K mais próximos. O ID desempata distâncias iguais |
| Atualizar texto | Percorrer jogadores conectados | Consultar os UUIDs dos espectadores do holograma |
| Editar só conteúdo | Recalcular visibilidade para todos | Atualizar espectadores e suprimir metadados iguais |
| Editar posição | Mandar metadados sem mover a entidade | Reavaliar visibilidade e recriar a entidade virtual para quem ainda a vê |
| Reagendar | Acumular entradas antigas até vencerem | Manter uma entrada por ID com o menor prazo entre conteúdo e página |
| Trocar página individual | Invalidar a sessão inteira | Atualizar o holograma selecionado e guardar a página enviada para validar cliques |

O limite K vale para a seleção automática. Exibições explícitas podem exceder K e ignorar a distância, mas respeitam dimensão, permissão, modo espectador e estado habilitado. A saída do jogador remove sua associação aos hologramas. A ocultação preserva a preferência de página e descarta o estado de clique e a assinatura de renderização.

O cache guarda uma página por holograma. Texto estático pode ser reutilizado até uma edição ou troca de resolvedores. Texto global com placeholders vale pelo tick atual. Cada resolvedor que lê dados individuais deve declarar `isPlayerScoped() == true`. O resultado personalizado ou animado fica fora do cache compartilhado.

## Agendamento e recarga

O último espectador que sai cancela o prazo de atualização. A primeira visualização seguinte calcula a página a partir do tempo decorrido, pulando ciclos completos. O prazo de texto recomeça a partir da nova visualização. A recarga registra todas as definições antes de sincronizar cada jogador uma vez. A remoção de entradas ausentes durante a recarga não apaga arquivos. O salvamento em lote exclui definições de execução temporária.

O formato v2 guarda ações, duração, permissão, flags e ajustes visuais de cada linha. O serviço lê a lista de strings antiga e cria uma cópia `.bak` na migração. Componentes Java persistidos ainda são convertidos em texto simples. Antes de voltar a uma versão antiga do mod, restaure os JSONs do formato anterior com o servidor parado.

## Medição

Ative `performance.debugMetrics` em `holograms.json` e execute `/bbholo reload`. O comando `/bbholo diagnostics` mostra o MSPT médio do servidor e uma janela de até 1.200 ticks do gerenciador. Os percentis p50 e p95 medem o tempo decorrido dentro do gerenciador. CPU e alocação são médias da thread durante essa execução. A alocação mede bytes criados, sem estimar o tamanho retido no heap. Quando a JVM não expõe esses contadores, o comando informa `n/d`.

O teste local registra 5.000 definições dinâmicas sem público e avança 1.500 ticks. A fila permanece no nível inicial. Para medir a carga em jogo, repita a mesma trajetória com a mesma quantidade de jogadores e compare percentis, MSPT e pacotes. Confira também a posição das linhas, o retorno após teleporte e a entrega de cliques em cada plataforma.

## Verificação local

`./gradlew :common:test --tests '*holograms*' :fabric:compileJava :neoforge:compileJava :forge:compileJava`

O teste de 100 renderizações conta chamadas ao resolvedor global no mesmo tick. A contagem mede trabalho evitado nessa etapa. O ganho de MSPT depende da carga real.

## Integrações e validação em jogo

`LiveContent.publish("tournaments", List.of("Ana · 12", "João · 10"))` recebe até vinte linhas já ordenadas. Passe `null` para devolver a leitura ao placar. `LiveContent.event("final", deadline)` recebe um `Instant` para o marcador `{event:final}`. Os módulos devem republicar esses dados após reiniciar. `LiveContent.invalidate("sales")` sinaliza mudança sem abrir uma consulta por jogador. Com público, as consultas de saldo, vendas e profissões são agrupadas por chave com intervalo mínimo de 100 ticks e atualização periódica de 1.200 ticks.

Ao testar cada plataforma, confira com dois jogadores a navegação independente, o clique com Shift, a revogação da permissão de linha e a remoção da área clicável após mudar de página. Use um item personalizado com nome e encantamentos, recarregue e compare o resultado. Mova o NPC entre dimensões, desative-o e reative-o. Compare os contadores de pacotes com e sem público antes de avaliar o ganho de desempenho.
