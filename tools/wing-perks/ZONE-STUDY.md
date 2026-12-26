# Jade e Eclipse no perfil 1.8.4F

**GO para estudar o sorteio em laboratório. NO-GO para vender os dois bônus como perceptíveis.** O estudo não altera o servidor, os treze outros conectores, o cliente ou a janela de HML. Nenhuma configuração de produção foi lida pela rede.

## Onde se perde a elegibilidade

O bytecode de PlayerSpawner.tick cria a SpawnCause com o gerador e o titular antes de getZoneInput. Esse é o primeiro ponto com atribuição direta. O centro nominal fica a 16–64 blocos no perfil local. Cada eixo começa em ceil(centro − 4) e percorre oito colunas. A entidade fica no centro da coluna. São no máximo 4,5 blocos de aproximação por eixo. Mesmo em terreno plano, acima de 10 + 4,5√2 ≈ 16,364 blocos não há interseção. A direção do movimento afeta o ângulo. Restrições verticais, influência, vizinhos, cap e terreno ainda podem eliminar a tentativa.

Spawner.calculateSpawnActionsForArea aplica constrainArea, verifica a área carregada e conta a população numa caixa de 48 × 1000 × 48 antes de gerar e resolver posições. O seletor escolhe habitat e espécie antes da posição. Aumentar o peso de uma posição ausente continua impossível. PokemonProperties.roll só calcula o shiny depois que a posição foi definida. Um encontro distante que se aproxima depois já passou pelo sorteio.

## Contrafactuais sem alterar o jogo

ZoneStudy.java mantém o centro, a altura e 64 colunas. Em cada cenário, controle e equipado têm a mesma geometria. O lado maior fica no eixo de maior deslocamento. Se alguma coluna do retângulo violar a margem de oito blocos, usa a zona original. A hipótese é um jogador parado em posição fracionária aleatória, uma escolha por segundo em terreno plano uniforme, sem bloqueios ambientais e sem saturação. Cinco milhões de tentativas com a mesma semente nos três cenários. O ganho de Jade soma a diferença de probabilidade em tentativas liberadas pelo intervalo de 60 s. Eclipse usa base 1/8192, com 29 segundos de espera após cada segundo elegível. A expectativa usa a probabilidade estimada de escolha local, evitando extrapolar os poucos acertos de uma única amostra rara.

| Zona | Com posições dentro e fora | Locais/h sem asa | Jade adicionais dentro/h | Shiny adicionais/h |
|---|---:|---:|---:|---:|
| 8 × 8 original | 60 | 0,000675 | 0,0000675 | 0,0000000082 |
| 16 × 4 | 112.706 | 3,999 | 0,1723 | 0,0000473 |
| 32 × 2 | 196.541 | 8,548 | 0,2577 | 0,0000976 |

A alteração de geometria domina o efeito. Ativá-la só ao equipar multiplicaria a frequência local muito além de 10%, inclusive para Eclipse. Usá-la também no controle exige uma regra neutra de encontros, com nova validação de biomas, distância, cap, proteções e isolamento. As duas variantes ficam fora do JAR. Mesmo em 32 × 2, o ganho de Jade equivale a uma posição local adicional em cerca de 3,9 h, sem aumentar o número total. As previsões não medem uma partida nem representam a produção.

Com 20 TPS, mesmo com acesso permanente ao sorteio, 120 aplicações/h × 0,10 / 8192 = 0,00146484 shiny adicional/h, em média um extra por 682,7 h no melhor caso contínuo. O valor real pode variar com a base, o TPS e o ambiente. Mesmo oito escolhas independentes por segundo na mesma zona de 32 × 2, hipótese de sensibilidade sem simular o cap, dariam cerca de 0,00044 extra/h. A promessa de percepção frequente exige rever o desenho do benefício. Uma indicação de tentativa elegível não é um shiny adicional.

## Reproduzir

Executar com Java 21 no projeto. O teste nativo usa a dependência mapeada, dois jogadores simulados, uma SpawningZoneInput 16 × 4 de centro idêntico e duas posições sintéticas com pesos 1 e 15. Com titular exclusivo, a posição interna passa de 6,25% a 6,875% e o denominador de shiny de 8192 para 8192/1,10. Com outra conta a três blocos, pesos e denominador ficam intactos. O teste também troca o UUID do gerador e verifica repetição e limpeza após exceção. Não abre mundo.

```sh
java -Xmx96m tools/wing-perks/ZoneStudy.java
./gradlew --no-daemon --max-workers=1 --no-configuration-cache --configure-on-demand \
  -PftbMods="$MODS" -Pcobblemon_fabric_version_id=1.8.4F -I tools/wing-perks/native.gradle \
  :fabric:test --tests '*WingZoneStudyTest'
```
