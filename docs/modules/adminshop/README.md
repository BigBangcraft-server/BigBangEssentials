# AdminShop

Loja virtual administrativa independente do ChestShop físico de jogadores.

## Contrato com BigBangGyms e teste curto de release

O Mixin obrigatório `com.bigbangcraft.gyms.mixin.AdminShopGate` de BigBangGyms 0.5.4 intercepta em `HEAD` um único método de instância de `AdminShopTransactionService`. O método é privado e a assinatura faz parte do contrato em runtime.

```java
private CompletableFuture<Result> runSingleTransactionPipeline(
        ServerPlayer player, String productId, Operation operation, int quantity)
```

Toda compra, venda e venda cotada por `/sellall` deve passar pela mesma trava antes de reservar ou alterar itens e saldo. Não sobrecarregar o nome. Alterações de assinatura exigem coordenar a versão de Gyms e validar os JARs remapeados juntos. As builds 1612 e 1613 acrescentaram `InventorySale.Line` e falharam na injeção. A correção `de5e44e9` preserva os quatro parâmetros e mantém a cotação imutável separada por venda. O teste unitário `InventorySaleTest.gymGateHasOneCompatibleInjectionPoint` verifica o descritor no código.

Para releases que alterem AdminShop, `/sellall`, essa assinatura ou a integração do Gyms, executar este teste focado no runner local já usado pelos ensaios de gemas. Usar o checkout do Essentials e uma pasta de evidências nova. O comando padrão verifica o 1614 sem a nova loja de gemas.

```sh
cd ~/Documentos/java/BigBangEssentials
~/.local/bin/codex-minecraft -- unshare -Urn python3 -B -u \
  tools/bigmoncraft/smoke_adminshop_gyms.py \
  "$HOME/Documentos/Codex/sellall-20261224/smoke-gyms-$(date +%Y%m%d-%H%M%S)"
```

Para outro candidato, acrescentar `--jar /caminho/candidato.jar --sha256 HASH_ESPERADO` à linha de comando. Obter o SHA-256 do manifesto independente do build. Para reposicionar o mesmo Gyms, usar `--gyms /caminho/bigbanggyms-0.5.4.jar`. As referências do laboratório estão na tabela.

| Artefato | SHA-256 esperado |
|---|---|
| Gyms 0.5.4 | `0da7e5685cd8b18d5e0d6dfe230dd667917bd3a123f154e805fe88ecce072b50` |
| Essentials 1614 | `d184ed45935e6aa2dda786365ecf8303f34d421371008eeeb43675b3773549b1` |
| Essentials 1615 com gemas | `1635be34b9306caa0c0a31ca3565df675909a205268cb48a659dc93ca7ba38c3` |

O teste usa um JDK 21, Python 3.11 ou superior com Pillow, Minecraft 1.21.1 com Fabric, o cliente gráfico em Xvfb, bibliotecas locais do runner, mods em `cobblemon/servidor-teste/mods` e o aceite do laboratório vanilla já existente. O jogador sem OP recebe só o nó `bigbangessentials.adminshop.money` no LuckPerms descartável. O espaço de rede tem apenas loopback. O catálogo sintético de uma pedra usa preço fixo de compra 0,72 e venda 0,11. Mundo, banco e sonda são temporários. Nenhum comando do roteiro acessa o backend da rede.

A aprovação exige saída zero e `PASS AdminShopGate`. Conferir `java.log`, `SHA256SUMS`, versões e inicialização do Gyms em `console.log`, `client.log`, capturas e `states.json`. A sonda temporária usa a própria API de transações para compra e venda unitárias. O teste de venda do inventário usa cliques em `/shop` e `/sellall`. A sonda ativa a trava real `shoppingLocks` para o UUID de teste depois de abrir a primeira confirmação.

| Etapa | Pedras | Variação de saldo desde o início |
|---|---:|---:|
| Antes, com crédito sintético | 7 | 0 |
| Compra e venda unitárias bloqueadas, confirmação de /shop e /sellall bloqueadas | 7 | 0 em cada tentativa |
| Venda de sete após retirar a trava | 0 | +0,77 |
| Compra de uma | 1 | +0,05 |
| Venda de uma | 0 | +0,16 |

Este ensaio comprova o comportamento do Mixin com a trava ativa. A entrada e a saída de uma partida real continuam como homologação separada da sessão Addons. O teste curto também não substitui a validação do celular e do catálogo completo da rede.

### Instalação e verificação

Um JAR instalado em disco é identificado pelo SHA-256 e pelo manifesto interno. A versão carregada é a do log de inicialização do processo atual. O resultado do laboratório vale para os hashes testados. Só registrar ativação verificada no backend após conferir a versão carregada, a inicialização do Gyms e o funcionamento da loja naquele ambiente.

## Acesso

| Comando | Loja | Moeda |
|---|---|---|
| `/shop` | Admin Shop | money |
| `/sellall` | Revisar e confirmar venda do inventário | money |
| `/cash` | Cash Shop | gems |
| `/gemas shop` | Alias do Cash Shop | gems |
| `/adminshop reload` | Recarrega configuração | administração |

`/adminshop reload` exige OP nível 2 ou `bigbangessentials.adminshop.admin`. O módulo pode ser desativado
com `modules.json > adminshopEnabled: false` e passa a valer no próximo
reinício; isso remove os comandos do AdminShop, sem afetar o ChestShop nem
remover configuração, estado ou tabelas SQL.

## Arquivos

| Arquivo | Uso |
|---|---|
| `world/serverconfig/bigbangessentials/shops/<loja>/<categoria>.yml` | Catálogo editável, um arquivo por categoria |
| `world/serverconfig/bigbangessentials/adminshop.yml` | Compatibilidade e migração |
| `bigbangessentials/adminshop_state.json` | Fallback/migração local |
| banco de `config/database.json` | Estado principal quando SQL está disponível |
| `world/serverconfig/bigbangessentials/menus/adminshop_*_menu.yml` | Layout |

Na primeira inicialização, o catálogo é dividido automaticamente em arquivos
YAML por categoria. Edite, por exemplo,
`shops/money/blocks.yml` e use `/adminshop reload`.

Para criar uma categoria, copie um arquivo de categoria para
`shops/money/<nova-categoria>.yml`, ajuste `category`, `title`, `icon`, `order`
e `products`, e use `/adminshop reload`. Para alterar somente o preço:

```yaml
products:
  blocks_1:
    price:
      buy: 100
```

Também é possível editar pelo servidor:

| Comando | Ação |
|---|---|
| `/adminshop category list <loja>` | Lista categorias e quantidade de itens |
| `/adminshop category create <loja> <id> <título>` | Cria uma categoria |
| `/adminshop category delete <loja> <id>` | Remove categoria vazia |
| `/adminshop item setprice <id> buy\|sell <valor>` | Altera preço de um item |
| `/adminshop item addhand <loja> <categoria> <id>` | Adiciona o item da mão |
| `/adminshop item remove <id>` | Remove um item |

Os IDs de loja aceitam maiúsculas/minúsculas e também a moeda (`money` ou
`gems`).

`/shop` é exclusivamente AdminShop; não é alias do ChestShop. As ações do menu
usam uma saga assíncrona: SQL/economia não bloqueiam o servidor, enquanto
inventário e comandos retornam ao thread do servidor. Produtos `command` devem
conter `{transaction}`; uma entrega ambígua fica visível para reconciliação.

## Catálogo

Cada loja é uma entrada em `stores`. Os IDs de produto devem ser únicos.

```yaml
# shops/money/blocks.yml
store: money
category: blocks
title: "§aBlocos"
icon: "minecraft:grass_block"
order: 10
products:
  diamond:
    store: money
    category: blocks
    displayName: Diamante
    itemId: "minecraft:diamond"
    quantity: { defaultQuantity: 1, options: [1, 16, 64], max: 64 }
    price: { buy: 100, sell: 25 }
```

`stock: -1` e `limit: -1` significam ilimitado. `command` cria um produto
entregue pelo comando do servidor e esses produtos nunca podem ser vendidos.
Use `item` com o formato do `ItemSerializer` para preservar componentes
customizados; `itemId` basta para itens vanilla.

## Preços dinâmicos

Ative por produto:

```json
"dynamic": {
  "enabled": true,
  "step": 0.05,
  "minMultiplier": 0.50,
  "maxMultiplier": 2.00
}
```

O preço atual é `preço-base × clamp(1 + step × demanda, mínimo, máximo)`.
Compra aumenta a demanda e venda reduz. A demanda fica limitada entre menos
1000 e mais 1000, é persistida em SQL e o menu mostra o preço vigente. O valor
é recalculado e validado no servidor no momento da transação.

## Transações

O serviço valida produto, permissão, preço, limite, estoque, saldo e inventário
antes de reservar estado. A operação financeira e o journal usam chaves
idempotentes; falha de entrega, SQL ou compensação termina em rollback confirmado
ou `RECONCILIATION_REQUIRED`.

- money usa `EconomyManager`;
- gems usa reserva/captura e restauração do saldo original em rollback;
- itens são comparados com componentes, não pelo nome exibido;
- IDs e uma janela curta contra clique duplo evitam duplicações;
- falha de entrega ou persistência restaura item, moeda, demanda, limite e
  estoque.

## SQL

A migração `V015CreateAdminShopTables` cria:

| Tabela | Conteúdo |
|---|---|
| `adminshop_state` | Estoque restante por produto |
| `adminshop_limits` | Uso do limite por jogador/produto |
| `adminshop_demand` | Demanda dos preços dinâmicos |
| `adminshop_transactions` | Auditoria de transações concluídas |

SQLite e MySQL usam o `DatabaseManager` e suas migrações normais. Se o banco
estiver indisponível, o módulo usa JSON; quando o SQL estiver vazio, o estado
JSON existente é importado para as tabelas.

## Permissões

As permissões da moeda são obrigatórias tanto para abrir quanto para transacionar
(inclusive em menus já abertos):

| Permissão | Acesso |
|---|---|
| `bigbangessentials.adminshop.money` | `/shop` e produtos de money |
| `bigbangessentials.adminshop.gems` | `/cash`, `/gemas shop` e produtos de gems |
| `bigbangessentials.adminshop.admin` | `/adminshop reload` e administração |
| `bigbangessentials.adminshop.audit` | Inspeção de transações AdminShop |

O campo opcional `permission` do produto continua sendo uma restrição adicional.
Todas são verificadas por `PermissionAPI.hasPermission`, funcionando com o sistema
interno, LuckPerms, FTB Ranks e adaptadores configurados.

## Limites do v1

Não há editor gráfico, leilão, venda rápida, sincronização entre servidores ou
preços baseados em jogadores online. Esses recursos devem permanecer separados
do motor de transação e do ChestShop.
