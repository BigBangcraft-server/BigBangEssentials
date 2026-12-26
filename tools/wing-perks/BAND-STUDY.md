# Decisão de laboratório para Dragão de Jade e Mariposa do Eclipse

Estudo histórico anterior ao ensaio Fabric. A decisão atual para as duas asas está em [BANDS-FABRIC.md](BANDS-FABRIC.md).

**Manter desligado.** Proponho avaliar Jade entre 16 e 32 blocos e um diário de observações para Eclipse entre 16 e 64. O diário é uma opção de produto distinta e não deve ser anunciado como aumento de shiny. Os treze outros benefícios não dependem desta escolha.

O simulador está em tools, fora do JAR. O arquivo band-study.properties fica em OFF com raio 10. A configuração original do jogo permanece intocada. Não ampliar só a configuração do JAR. O adaptador atual limita a distância a 10 e a proteção de terreno verificada em torno do jogador não cobre alvos a 32 ou 64.

## O que medimos

Faixa é a distância euclidiana até os pés da entidade, com os dois extremos incluídos. O centro da zona continua a 16–64 e as 64 colunas continuam nas posições originais. A integração numérica considera terreno plano ideal, posições do jogador uniformes dentro do bloco, ângulo isotrópico, centro radial uniforme e uma seleção a cada intervalo. Supõe colunas válidas com pesos iguais para a espécie já escolhida. Há duas resoluções de 49.152 e 98.304 zonas determinísticas por faixa, sem sorteios novos. A diferença entre as duas estimativas de elegibilidade foi inferior a 0,1 ponto percentual. Não representa medição de campo.

| Indicador | 16 a 32 | 16 a 64 |
|---|---:|---:|
| Centros nominais da zona na faixa | 33,33% | 100% |
| Posição final na faixa antes de bônus | 30,53% | 95,88% |
| Zonas em que Jade pode aplicar os 10% completos | 16,11% | 8,20% |
| Jade, encontros deslocados para a faixa por hora com 60 seleções/h | 0,412 | 0,330 |
| Jade, mesmo indicador com 360 seleções/h | 1,369 | 1,406 |
| Eclipse, sorteios ajustados/h com 360 seleções/h | 68,23 | 118,31 |
| Eclipse, shiny adicionais esperados/h com 360 seleções/h | 0,000833 | 0,001444 |
| Diário, pontos extras/h se cada seleção resultar em uma observação confirmada, 360/h | 6,82 | 11,83 |

São cenários com titular autorizado, sem terceiros, após os filtros do ambiente e antes das pausas dos bônus. A frequência de seleções disponíveis precisa ser medida. O ensaio com duas contas simuladas a três blocos dá ganho zero em todos os modos.

**Jade.** Se p é a soma das probabilidades na faixa, transferir 0,10 × p exclusivamente das posições além do limite superior. Não tocar nas posições abaixo de 16. Exigir massa distante suficiente ou preservar a tentativa inteira sem cobrar a pausa. Exemplo com 10% abaixo de 16, 40% dentro e 50% além resulta em 10%, 44%, 46%. Preservar proporções internas de cada grupo. A faixa maior tem menos oportunidades porque muitas zonas já estão inteiramente dentro dela. Trata-se de aproximar encontros existentes. Nenhum Pokémon é acrescentado. A diferença estimada entre 32 e 64 a 360/h é pequena e muda de sinal a 60/h.

**Eclipse.** Multiplicar apenas a probabilidade individual antes do primeiro checkRate por 1,10, de 1/8192 a cerca de 1/7447. A pausa de 30 segundos limita o ganho. Mesmo com 360 seleções/h, a diferença esperada equivale a um shiny adicional a cada 1.201 h ou 692 h, respectivamente. Não há garantia de tempo para um jogador. A conta usa q para a fração elegível e k para quantas seleções são bloqueadas após cada aplicação. Em seleções regulares e independentes, aplicações por hora = seleções por hora × q / (1 + k × q). Para intervalos de 10 segundos, k vale 5 em Jade e 2 em Eclipse.

## Alternativas pessoais para Eclipse

1. **Diário de campo, testado como política offline.** Após o jogador observar voluntariamente uma criatura natural distinta e já visível, registrar 1,1 ponto de pesquisa visual em vez de 1. Dez observações válidas rendem 11 pontos. Mostrar progresso privado a cada ação. O marco pode revelar uma ilustração de variante shiny no diário, sem gerar Pokémon, item, entrada na Pokédex, XP, ranking ou moeda. Não combinar com o multiplicador de shiny. Para 60 observações já elegíveis e espaçadas por hora, o ganho é de seis pontos independentemente do raio.
2. **Registro fotográfico, proposta.** Aplicar os mesmos 10% ao progresso de um álbum cosmético privado após fotografia validada pelo servidor. Oferecer comparação com a variante shiny apenas no álbum. Requer confirmação server-side da ação e proteção contra repetição. Não usar radar ou pistas que revelem a localização de um shiny real.

## Condições antes de qualquer teste em mundo

- PlayerSpawner.tick, causa, sessão e revisão do titular devem coincidir. Provar asa, recibo vigente, limite populacional livre, evento natural único e ausência de isca. Não inferir proprietário por proximidade. O diário deve associar também o UUID da criatura à ação real do titular e persistir o crédito único por encontro, inclusive após reconexão.
- Veto de terceiros até 160 blocos, PvP, ranking, Safári, atividade, combate e região no jogador e em **cada posição afetada**. Verificar todos os chunks necessários sem forçar carga. Negar na ausência de prova. Em área compartilhada, sem isolamento demonstrado até o fim do encontro, manter o sorteio original. Exigir isolamento inclusive de alertas, captura, trocas e efeitos persistentes no ranking.
- Recomendação de primeira homologação em modo de observação. Contar seleções válidas, fração na faixa, vetos, pausas e ganho esperado sem trocar pesos ou alterar entidades. Só considerar ativação com dados reais, duas contas e aprovação de produto. Para o diário, a entidade permanece intocada e apenas o titular recebe o registro.

## Reproduzir com Java 21

No diretório tools/wing-perks, executar os comandos abaixo. O primeiro avalia ambas as faixas como projeções com o arquivo desligado. Os demais selecionam um cenário local e não escrevem configuração.

```sh
sh band-study.sh
sh band-study.sh JADE 32
sh band-study.sh ECLIPSE 64
sh band-study.sh JOURNAL 64
sh check.sh
```

As asserções cobrem os extremos, massa disponível, repetição, pausa, revisão, recibo ausente e expirado, titular divergente, vizinho, área e ranking, além da retirada separada de cada prova de segurança. A simulação usa os tipos do contrato WingBenefits com evidências sintéticas. O código não lê o mundo nem concede créditos reais.
