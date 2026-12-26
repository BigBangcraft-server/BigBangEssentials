# Jade e Eclipse no Fabric 1.21.1 com Cobblemon 1.8.4

Candidato 1651 para laboratório. A simulação em BAND-STUDY.md precede esta implementação.
Sem trialPlayer os efeitos ficam desligados. Sem a segunda opção o ensaio mantém dez blocos.
Somente em servidor isolado com vendas e PvP desligados, Addons compatível e exclusão de ranking validada,
usar estas opções JVM antes de -jar, substituindo o UUID pela conta de teste autorizada.

    -Dbigbangessentials.wings.trialPlayer=<UUID>
    -Dbigbangessentials.wings.naturalBands=jade32-eclipse64

Remover as opções encerra a participação no próximo arranque. Não concede licença ou equipamento.
As faixas medem distância tridimensional até a posição candidata, incluindo os limites.
Só vale o PlayerSpawner da própria causa e sessão. Os vetos do ensaio continuam necessários.
Alvo descarregado, protegido ou de proteção indeterminada invalida o ajuste.

* Jade aumenta em 10% relativos o peso de 16–32 usando como fonte somente posições além de 32.
  Exemplo com 100 unidades, 20 na faixa e 80 fora, resulta em 22 e 78.
  Abaixo de 16 permanece intacto. Sem saldo suficiente mantém a seleção original. Máximo de um
  ajuste a cada 60 s. Não cria tentativas, aumenta cap nem escolhe espécie. Custo linear no número
  de posições da seleção elegível.
* Eclipse multiplica por 1,10 a probabilidade individual de um sorteio elegível em 16–64 a cada
  30 s no máximo. Em 1/8192 passa a 1,1/8192, diferença de um shiny esperado a cada 81.920
  sorteios ajustados. A 118 ajustes/h seriam cerca de 694 h por adicional em média. Mesmo a
  120/h seriam 683 h. Não muda a configuração global. A expectativa agregada de shinies aumenta
  pelos sorteios privados, sem retirar chances de outros. Sem promessa de ganho perceptível por sessão.

## Evidência de laboratório

Mundo plano local com Fabric FakePlayer e PlayerSpawnerFactory nativo, um titular simulado.
O auxiliar de teste substituiu sessão, direito, seleção e espera inicial. Não verificou compra,
login real, cliente Addons, Safari ativo ou integração com ranking em execução.

* cadencia.log usa tick normal, sem remover entidades nem controlar aleatoriedade. Em 51 nascimentos
  houve ajuste de Jade de 6,25% para 6,875% e Eclipse de 0,01220703125% para 0,013427734375%.
  São parâmetros registrados no gatilho, não frequências observadas.
* overlap.log usa temporizador acelerado, remoção de entidades após registro e um auxiliar externo
  que devolve 2100/16777216 no checkRate entre os dois limiares. Nos 50 nascimentos de Eclipse
  com vizinho a três blocos houve zero ajustes e zero shinies. Sem vizinho houve shiny marcado
  para o titular em distância² 2929 e, ao trocar de sessão para Jade, ajuste de 67,1875% para
  73,90625% e nascimento marcado em distância² 785. boundary.log registra outro caso com Jade
  de 9,375% para 10,3125%. initial.log é exploratório sem controle do sorteio.
* Testes focais de WingZoneStudyTest, NaturalWingTest, NativePositionTest e
  WingTrialTest.rankingRequiresExclusion mais sh tools/wing-perks/check.sh.
  Evidências externas em cobblemon/validacoes/asas-faixas-1651/evidencias.

GO apenas para ampliar a homologação dos dois gatilhos. Antes de liberar, validar com dois clientes,
recibo e expiração reais, reentrada, captura por terceiro, áreas e atividades protegidas, ranking,
custo por tick e frequência por hora no modpack completo. Se a meta de Jade for aumentar contagem
total ou a de Eclipse garantir percepção frequente, estas faixas não entregam essas metas.

## Decisão sobre o multiplicador de Eclipse

A asa continua sendo de shiny natural. O estudo anterior de diário não faz parte do candidato.
Modelo com taxa base 1/8192 do servidor de teste, sem outros bônus. Considera apenas sorteios
elegíveis ajustados em dez horas, com 118 por hora como hipótese otimista. Nenhuma das linhas
é medição de incidência. As contas ignoram shinies obtidos fora da faixa ou durante a pausa.

| Fator | Chance por ajuste | Chance de pelo menos um em 10 h | Horas por adicional a 118/h | Horas por adicional a 60/h |
|---|---:|---:|---:|---:|
| Base | 1/8192 | 13,42% | — | — |
| 1,10 atual | ≈1/7447 | 14,65% | 694 | 1365 |
| 1,25 | ≈1/6554 | 16,48% | 278 | 546 |
| 1,50 | ≈1/5461 | 19,43% | 139 | 273 |
| 2,00 | 1/4096 | 25,03% | 69 | 137 |

Para fator m e n ajustes/h constantes e independentes, a chance em dez horas é
1 − (1 − m/8192)^(10n). O tempo médio por adicional é 8192/((m − 1)n).
A faixa de avaliação sugerida é 1,25–1,50. Em 1,50 o ganho de seis pontos percentuais
sobre a base em dez horas ainda deixa cerca de quatro em cinco jogadores sem shiny nesse
conjunto de sorteios. Mesmo o dobro não garante percepção em uma sessão. Qualquer mudança
exige decisão de produto e controle da oferta agregada. O JAR continua em 1,10.

## Ensaio de integração do build 1661

O filtro trialWings entrou em 2e49fad7. Para repetir apenas os dois benefícios, usar o argumento
trialPlayer do titular offline excluído e @natural.args desta pasta antes de -jar no servidor
descartável. Não combinar com personal.args, pois a última lista substituiria a anterior.
Preservar a opção de faixa ao consolidar a lista. Omitir apenas trialWings seleciona os quinze
no ensaio do titular. Sem trialPlayer, nenhuma dessas opções concede benefício.
O SHA-256 do build 1661 não corresponde ao manifesto Skills HML20. Uma nova combinação validada
será necessária antes de instalar. Não substituir o Essentials 1641 do HML20.

AsaSol e AsaLua são clientes de protocolo offline em um namespace de rede com apenas loopback.
O servidor carregou Addons Vitrine.2, Cobblemon 1.8.4, Safári 0.1.4, Leaderboards 0.1.0,
Instances, Eventos e Cobbreeding. Mundo plano, distância de simulação 5, dificuldade pacífica,
20 ticks/s nominais. Sem alterar a taxa de spawn, os sorteios, o relógio ou as vendas.
O auxiliar contou carregamentos de entidades, que podem incluir recargas de chunks. Usar os
registros natural LOCAL para identificar ajustes efetivos.

O mundo começa com SQLite vazio. Um arquivo legado contendo os dois recibos fictícios não
autorizou o equipamento. A mesma fixture no SQLite, em operações DEBIT concluídas de 50 gemas,
foi lida pelo Addons e pelo Essentials. Não houve checkout. A conta de controle não tem recibos.
O auxiliar atrasou uma renovação da prova por 360 ticks, sem modificar validUntil ou a seleção.
O teste de ranking enviou a mesma métrica safari.captures pela API com eventos independentes.
O teste da área compara a posição aberta com um ponto carregado no interior de um pad configurado.
Não representa uma expedição completa nem captura competitiva.

Para verificar o log preservado, usar python3 -B tools/wing-perks/verify-bands.py CAMINHO_DO_SERVER_LOG.
O pacote de evidências fica em cobblemon/validacoes/asas-integracao-1661.

### Resultado de servidor com 1661

* Sem recibo, o comando de equipamento falhou. A API de ranking rejeitou o titular da prova e
  gravou o controle. O ponto de Safári foi vetado e o ponto comum permitido.
* Com a vizinha a três blocos, o contador de carregamentos passou de 94 a 96 entre os ticks
  1411 e 1609, sem ajuste. A vizinha saiu às 12h14m51. Às 12h14m53, Eclipse ajustou a chance em
  distância² 765 para 1,1/8192. Nenhum shiny foi observado nessa rodada.
* A troca bloqueou o uso imediato. Na reconexão, a prova começou vazia. O ensaio reenviou o
  comando de equipamento. Após a espera, Jade passou de 65,625% para 72,1875% em uma seleção
  natural durante caminhada. Uma entidade nasceu marcada para o UUID correto. A distância²
  1023,214 se refere à borda elegível da seleção, não à posição final.
* A prova válida até o tick 3228 estava vencida no 3390. A renovação foi confirmada no 3510.
  Ao invalidar as operações fictícias, o SQLite já retornava vazio no 3698 enquanto o cache
  continuava elegível. No 3937 os direitos estavam vazios e o efeito bloqueado. Renovação
  a cada 200 ticks com validade máxima de 260 desde o pedido. Não oferecer revogação instantânea.
  A asa comprada é permanente e não há informação de prazo de licença nesse contrato.

GO de laboratório para os dois gatilhos. NO-GO comercial. Faltam contas autenticadas de teste,
cliente Porto completo, partida de Safári, captura de entidade privada com terceiro, perfil de
desempenho no conjunto completo e aceite da janela de cache. A diferença estatística por hora
continua sendo projeção. Não houve alteração de código de execução nesta rodada.
