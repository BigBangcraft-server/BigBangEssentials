# Decomposição de folhas no Fabric 1.21.1

Somente servidor. A aceleração vem desligada. Depois de verificar as proteções do pack,
adicione as opções desejadas à JVM do servidor antes de `-jar` na próxima partida programada.

| Opção | Padrão | Efeito |
| --- | --- | --- |
| `-Dbigbangessentials.leaves.enabled=true` | false | Ativa a fila |
| `-Dbigbangessentials.leaves.delay=12` | 12 | Espera em ticks, de 8 a 100 |
| `-Dbigbangessentials.leaves.budget=12` | 12 | Máximo de candidatos por tick no servidor, de 1 a 32 |

Para reverter, remova a opção de ativação na próxima partida. Não instale o datapack junto.
Confira regiões do Essentials, FTB Chunks, spawn, Safari e Gyms. A fila rejeita áreas
protegidas e falhas nessas consultas. Com Gyms, segue o contrato de versão das asas
(0.5.4 sem Coroa, 0.5.5 com veto por bloco). Outros protetores não têm uma API universal
para eventos naturais. Mantenha desligado se houver proteção sem integração.

A fila observa a atualização vanilla de distância após quebra, explosão ou movimento de
madeira. Só atende blocos em `#minecraft:leaves` que usam o tick de distância de
`LeavesBlock`, passam a distância 7, não persistem e aceitam ticks aleatórios.
Uma busca local de até seis passos verifica `#minecraft:logs` antes do tick natural,
inclusive após recolocar madeira. O bloco executa seus próprios drops e tratamento de água.
Mod que substitui essa rotina precisa ser validado antes de habilitar.

Até 64 chunks, 128 posições por chunk, quatro verificações por chunk a cada tick.
Excesso, espera superior a 100 ticks após o prazo, média de 50 ms/tick ou mais,
chunks sem vizinhança carregada e randomTickSpeed zero deixam o trabalho ao jogo.

## Validação de homologação

Com datapacks normais e jogador sem privilégios, compare carvalho e uma árvore de mod
ao cortar o último tronco. Repita com outro tronco conectado, folha manual e folha
alagada. Confira água, ausência de drops duplicados, explosão, pistão, fronteira de
claim, spawn e saída do jogador antes do prazo. Compare com a opção desligada.

Referência de comportamento [Fast Leaf Decay](https://github.com/las-r/fast-leaf-decay/tree/a859be4eb811f93f655a18014883f61864a5cda3/data)
de Nayif Ehan, MIT. Implementação Java independente, sem arquivos do datapack.
