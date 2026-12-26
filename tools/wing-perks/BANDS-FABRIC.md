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
