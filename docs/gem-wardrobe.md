# Coleção de gemas no Fabric

O menu lê as quinze asas do catálogo efetivo. Os 47 cosméticos vêm do recurso interno validado `gem-shop/wardrobe.json`. Não copie as peças para `gem_shop.json`. O servidor rejeita produtos reservados inseridos pela configuração genérica.

Na galeria de `/gemas`, abra Categorias. As miniaturas e a tela de revisão usam metadados opcionais no menu existente. O servidor mantém o controle das ações de cada slot. Clientes sem os canais do provador, de aparência e de efeitos continuam com as categorias anteriores. Clientes com esses canais e sem as novas telas usam a apresentação genérica. Provar uma peça não a equipa.

## Controles

Todos os controles da coleção ficam desligados por padrão. Não altere as opções de pagamento, o updater nem as vendas externas para liberar a vitrine. A validação de cada categoria inclui um jogador comum no servidor e cliente que serão distribuídos.

- A vitrine requer `bigbangessentials.gems.shop`, `bigbangessentials.gems.wardrobe`, `bigminecraftaddons.wardrobe.preview` e `bigminecraftaddons.wardrobe.multiplayer`. A leitura das 23 peças de cabeça requer `bigbangessentials.gems.headXp.preview23` desde a inicialização.
- Chapéus custam 15 gemas. A compra depende de `bigbangessentials.gems.wardrobe.heads`, `bigbangessentials.gems.headXp.enabled`, da integração da seleção e de uma taxa válida por modelo. Mantenha a compra suspensa até confirmar o Skills ativo, a progressão natural e os limites de cada habilidade. Em salvage e smelting a prática é local e depende de `bigbangskills.headPractice.enabled`.
- Mochilas custam 25 gemas. O armazenamento requer `bigbangessentials.mochila.storage` e disponibilidade do provedor. A compra depende também de `bigbangessentials.gems.wardrobe.bags`. Cada recibo dá acesso a 54 espaços pelo ID permanente. Consulte [armazenamento](mochila-storage.md) e [retirada assistida](mochila-recovery.md).
- Efeitos custam 20 gemas. A compra requer `bigbangessentials.gems.wardrobe.effects`. A seleção permite um efeito por tipo. O pacote de observação alcança jogadores que acompanham a entidade em até dez blocos.

Para suspender compras, desligue apenas a opção de venda da categoria no próximo início coordenado. Preserve a carteira, os recibos, a preferência visual e o armazenamento de itens. Faça backup consistente do banco e dos dados de jogador antes de qualquer alteração. Um binário anterior pode liberar efeitos automaticamente com a vitrine ativa. Na reversão, desligue também a opção geral da coleção antes de voltar ao binário anterior. Preserve a configuração de Asas e o acesso aos compartimentos adquiridos.
