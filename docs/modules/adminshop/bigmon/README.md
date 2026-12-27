# Mercado das Ruínas • proposta para Fabric 1.21.1

Perfil opcional, exclusivo do servidor. A presença de `world/serverconfig/bigbangessentials/bigmon-money.enabled` ativa a lista fechada em [bigmon-money.json](../../../../common/src/main/resources/bigmon-money.json). O arquivo pode ser vazio. Sem o marcador o Essentials mantém o comportamento anterior. O catálogo do JAR é a referência para alterar preços em revisões futuras.

## Evidência local e resultado

O recorte de 19/12/2026 em `operacao/loja-venda-20261219/publicacao` confere com os 18 hashes de categorias em `depois.sha256`. A raiz histórica continha viagem e captura. Os módulos em `shops/money` com `shops/.modular` substituem os produtos da raiz. A pasta servidor-teste ainda tem só duas abas. Não houve consulta ao servidor ativo.

| Indicador | [Antes](antes.csv) | [Depois](depois.csv) |
| --- | ---: | ---: |
| Categorias | 18 | 8 |
| Ofertas | 1.275 | 58 |
| IDs de item distintos | 1.072 | 58 |
| Compra pelo jogador | 1.227 | 42 |
| Venda pelo jogador | 1.162 | 21 |
| Ambos | 1.114 | 5 |

Os CSVs listam preços unitários em coins. Preço vazio no novo arquivo significa direção desativada. No antigo, prevalece a flag mesmo com preço preenchido. Estoque e limite antigos eram ilimitados. Havia 38 ofertas de livro encantado, 28 de gerador, 35 por tipo de poção vanilla e flecha de efeito, além de pão, tocha e barco repetidos. Pão custava 4 ou 15,75 e agora custa 4 sem recompra.

Saem todos os IDs presentes em encantamentos (38 ofertas), música (14), ovos de criaturas (66), geradores (28), diversos (55) e outros itens (511, incluindo 17 cercas e portões). A lista explícita também deixa fora itens de invocação, poções vanilla ambíguas, Ultra Bola, recursos de fim de jogo, máquinas e equipamentos. Para manter uma base pequena, escolhemos 52 IDs já existentes e seis novos. Os drops comuns continuam vendáveis. Não há intervenção nas receitas, inventários, kits, spawns, trocas entre jogadores ou gemas.

| Categoria | Compra / venda pelo jogador | Motivo |
| --- | --- | --- |
| Captura | Pokébola 32 / —, Bola Grande 64 / —, bolotas vermelha 12 / 0,20 e azul 16 / 0,25 | Reposição e produção local |
| Cura e bagas | Poção 12 / —, antídoto 10 / —, suco 14 / —, Oran e Pecha 5 / 0,15 cada | Repor consumíveis e escoar colheitas |
| Blocos e decoração | 26 itens de 2 a 24, só compra | Construção sem pagar por desmontagem |
| Minérios | Cobre 16 / 0,75 e cinco materiais só para venda | A barra de ferro continua exigindo obtenção no jogo |
| Itens de mobs | Seis drops de 0,05 a 0,30, só venda | Renda limitada para excedentes |
| Agricultura e alimentos | Sementes e cinco alimentos para compra, cinco colheitas para venda | Evita recomprar alimentos preparados |

## Economia e hipóteses

* O JAR local Cobblemon Fabric 1.8.4+1.21.1 tem SHA-256 `77c4866b2e4c38afb488ed09b62ffd2729ce291dc793fca9c055c087f0b03978`. Conferimos os nove campos em CobblemonItems, modelos, nomes e receitas em data/cobblemon. O kit local inclui oito Pokébolas. A jornada de Gyms também referencia Pokébola. Não pagamos pela revenda dessas recompensas.
* Quatro vermelhas e uma barra de cobre custam 64 e rendem quatro Pokébolas, ou 16 por unidade contra 32 pronta. Duas vermelhas e duas azuis custam 56, mais ferro obtido fora da loja, para quatro Bolas Grandes. No caldeirão de acampamento, Pecha e frasco rendem antídoto, Oran e preparado medicinal rendem poção. Duas bagas e tigela rendem suco. Evitamos recomprar os resultados. A lista não contém blocos de metal para descompactar nem minério para minerar com Fortuna.
* Com escala 2 e HALF_UP, os preços em centavos dão o mesmo total por unidade ou lote. Os cinco produtos de mão dupla devolvem no máximo 4,69% do preço. As 12 novas opções vendidas pela loja não têm recompra. Incluem troncos, vidro, arenito, terracota, concreto branco, corrente, velas coloridas, folhas e líquen. Antes de promover, conferir especialmente gravetos e painéis de vidro nas trocas dos aldeões.
* O registro de implantação de 18/12 em operacao/economia-proposta-2026-12-18 aponta câmbio CD → coins a 1,25 com até 4.000 CD por operação e dia (5.000 coins), banco e loja padrão do CobbleDollars vazios. A cópia de teste diverge com 100 por vez, 300 por dia e esmeralda a 750 CD. Se essa oferta de depósito voltar, uma esmeralda pode equivaler a 937,50 coins antes do teto, contra 142,23 na compra antiga. A nova loja não vende esmeralda. Verificar também aldeões, comerciantes personalizados, descontos, datapacks e fallback dos arquivos do CobbleDollars. Não liberar com ponte de retorno lucrativa.
* A base SQLite de teste tinha zero transações AdminShop, contas econômicas e câmbios. Preços e cotas são hipóteses. Após ativação, comparar por SKU os volumes, débitos, créditos confirmados, quantidade de contas e saturação de cotas em 24 h e sete dias. Revisar primeiro ferro, cobre e fazendas automatizadas. Evitar dados individuais.
* Rodar `python3 tools/bigmoncraft/audit_money.py minecraft-common.jar Cobblemon-fabric.jar` em Python normal, sem -O. A simulação usa custo fracionário mínimo, sem cobrar combustível, e itera receitas com entradas e saídas explícitas. Nos dois JARs locais foram 1.991 candidatas, 208 itens alcançáveis e cinco revendáveis, sem lucro. Tags externas ausentes, retornos de recipientes, loot, crescimento, NPCs, máquinas, conversões especiais e outros mods exigem validação própria.

## Cotas de venda

O campo `limite_venda_dia` de [depois.csv](depois.csv) mostra unidades por jogador e produto. Vazio significa que não há cota. Nenhuma compra consome limite, nem a de cobre. O padrão cobre 14 itens de fazendas de ferro, afogados, bruxas, mobs, criação e colheita automática. Os tetos menores em ferro e cobre refletem o maior pagamento por unidade. As 14 cotas somam até 1.606,40 coins por UUID e dia. Não existe teto global. Bolotas, bagas, carvão, ametista e lápis-lazúli ficam livres. Monitorar automação, especialmente de bagas e bolotas.

O perfil usa [bigmon-daily-sales.json](../../../../common/src/main/resources/bigmon-daily-sales.json). Para personalizar, copiar esse arquivo para `world/serverconfig/bigbangessentials/`. A cópia substitui a lista inteira. Cada chave é um SKU vendável e o valor é a quantidade inteira positiva. Omitir o SKU retira a cota. Usar `/adminshop reload` após editar, verificar o log e validar. Configuração inválida bloqueia a loja de coins até correção e recarga. Nunca remover o marcador do perfil para ajustar preços ou cotas.

A reserva SQL serializa por produto e contabiliza as vendas de money por UUID e SKU na auditoria, da meia-noite de America/Sao_Paulo até a próxima meia-noite exclusiva. O instante da reserva define o dia. Transações pendentes ou em reconciliação contam até resolução. ROLLED_BACK e CANCELLED não contam. A chave primária tx_id impede registrar a mesma operação duas vezes. O cache da prévia é reconstruído na carga e a reserva SQL decide a venda. A manutenção normal preserva sete dias de auditoria. Não expurgar o dia corrente.

A atualização não exige DDL, reset ou replay. Contadores vitalícios em adminshop_limits permanecem intactos e são ignorados para estes SKUs. Vendas já auditadas hoje contam mesmo que a configuração tenha mudado. Compras antigas não reduzem a disponibilidade. Preservar o histórico e drenar transações antes de trocar o binário.

## Próxima sessão de implantação

1. Comparar a versão corrente, aliases do proxy, módulos, hashes do catálogo, permissões, menus, escala, banco e limites. Preservar ajustes posteriores de Gems, Gyms, Porto, votos e módulos. Gerar build integrado se o servidor já tiver outros commits. Guardar backup dos JARs, configurações e estado. Não substituir bases, clientes ou menus do Vender Tudo.
2. Em homologação isolada, com backend parado, instalar o Essentials Fabric integrado e criar o marcador ao lado de adminshop.yml. Preservar raiz e módulos para reversão. O perfil substitui todas as lojas de moeda money após a leitura inclusive no fallback. IDs bmc_ separam as reservas antigas. O editor administrativo recusa mudanças na loja gerenciada. Um conflito de IDs interrompe a carga do AdminShop. Verificar o log e o marcador em cada boot.
3. A configuração histórica paginava 28 produtos por tela com próximos botões condicionais por ID antigo. Os oito novos IDs cabem em uma tela cada. Conferir em adminshop_transaction_menu.yml se a prévia mostra `{context:limit_display}` e acrescentar essa linha à lore se faltar. Preservar botões condicionais buy_enabled e sell_enabled. Não trocar o layout de revisão ou confirmação.
4. Validar /adminshop validate, /shopping e /shop com e sem bigbangessentials.adminshop.money, compras, venda por quantidade, /vender tudo e /sellall com seleção, cancelamento e confirmação. Conferir inventário misto, última unidade da cota de venda e virada de dia, saldo e auditoria após reconexão, bloqueio durante partida e menus antigos. Conferir /gemas à parte. Repetir com cliente e proxy reais antes de promover. Os aliases são registrados na inicialização. Recarregar apenas o YAML não basta.
5. Para reverter, drenar transações, parar na janela autorizada, restaurar artefatos e configurações anteriores e remover o marcador. Isso reabre o catálogo antigo, portanto manter a loja indisponível até validar a política desejada. Preservar saldos, auditorias e inventários.

## Integração e testes

Não instalar o antigo JAR de laboratório 1641. A sequência de commits do Essentials é 7be7c916 (1675), ef429962 (1677 de laboratório), af8e2227 (contrato do Updater), 31bf2379 (perfil inicial) e 3607881e (folhas). Integrar pela principal atualizada. Reservar nova versão, conferir os sete pins de versão e conteúdo do Skills e validar junto a Gyms e Addons. Não ativar o Updater. O lote HML24 original continua NO-GO.

Testar o pacote adminshop de common em Java 21 e executar a auditoria de receitas acima. A suíte usa SQLite descartável, relógio controlado para meia-noite de Brasília e comandos Brigadier com jogador e serviço de menu simulados. Confirmar MySQL, proxy, cliente real, saldos, interface e concorrência entre processos na homologação integrada. O [patch de prévia](limite.patch) usa o layout de 19/12 com SHA-256 `7c035dcd13f35d33040048fda7acd847364788220c128d96a056eae6f5c1ba87`. Se o menu mudou, conciliar só a linha de limite.
