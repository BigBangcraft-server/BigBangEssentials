# Vitrine de gemas do BigMonCraft

Candidato isolado de desenvolvimento. Bases Essentials 26b76e9d, Safári 8294364 e Addons bc32de6. Preservar os ajustes posteriores da venda em lote na integração. Não reutilizar a versão homologada para distribuir os novos recursos.

## Uso no laboratório

- Abrir /gemas com o módulo de gemas saudável e a opção existente -Dbigbangessentials.gems.shop=true apenas em instância descartável. Manter a opção comercial desligada. Não há necessidade de creditar dinheiro ou gemas de contas reais.
- O primeiro acesso cria os arquivos ausentes em world/serverconfig/bigbangessentials/gem-shop a partir de common/src/main/resources/default-config/bigbangessentials/gem-shop. O catálogo gem_shop.json continua responsável pelos produtos permanentes. Asas custam 50 gemas. Uma asa com preço divergente fica indisponível.
- safari.properties define regional=17, shiny=17 e combo=30. O combo economiza 4 gemas diante das duas trocas individuais. O padrão enabled=false permite conferir a vitrine. Na cópia descartável, usar enabled=true para ensaiar. Reabrir o menu após editar. A confirmação relê o preço e confere no servidor a mesma oferta, jogador, permissão, menu, acesso, rotação, área pronta e efeitos.
- packages.properties segue o contrato do laboratório gem-pix. Os cinco pacotes ficam em prévia. Somente no build isolado de homologação, a opção -Dbigbangessentials.gems.pixSandbox=true admite o painel quando enabled e approved continuam false e GemPixMenu.open(ServerPlayer) existe. O provedor é responsável pela autorização, pelos preços finais, pela confirmação, pelo status e pela conta do pedido. Sem o módulo ou contexto, não há criação de pedido. O build comum não inclui o transporte. Consulte [o laboratório Pix](../../labs/gem-pix/README.md) para o perfil Fabric isolado e a confirmação por pedido.
- O cliente utiliza service_v1 com o tema do treinador, detalhes no sinal +, brilho e contagem regressiva nativos. Atualizar efeitos consulta o estado novamente. Homologar com o novo Addons para ver os modelos 731301 a 731315. Clientes antigos podem mostrar argila no lugar dos ícones. O servidor mantém o menu de baú quando o tipo de tela estiver ausente.

## Semântica dos efeitos

Os itens originais são concedidos por /safari admin booster e ativados com botão direito e confirmação fora da expedição. Repetir um item estende o prazo. A vitrine ativa diretamente os mesmos registros por UUID e tipo e recusa recomprar um efeito ativo. O combo ativa a região escolhida e shiny na mesma transação. Todos são pessoais, duram 30 minutos corridos mesmo offline e não concedem ingresso nem aumentam cotas de bolas. O Safári lê os prazos ao entrar ou retornar e compara com o relógio durante a expedição.

As seis regiões são floresta, deserto, oceano, vale, ruinas e draconico. Os padrões de Exploration são frequência ×3, população de 15 para 25 e, onde há habitats, pesos raro ×3 e muito raro ×2 e chance épica ×1,5 limitada a 100%. O limite é de uma tentativa por tick, com redução por inatividade após 30 e 60 segundos e pausa após 120. Ao expirar, encontros existentes permanecem. O shiny vale em todos os Safáris e multiplica por 5 a probabilidade base 1/shinyRate quando positiva. Os cartões leem os parâmetros em execução. Não há garantia de captura ou de encontro shiny.

## Recibos, falhas e retorno

Uma instância de Safári com um único diário SQLite por mundo. O identificador de confirmação nasce no servidor. gem_boost_orders permite um pedido pendente por jogador e bloqueia entrada e consumo do item durante a confirmação. O débito assíncrono da carteira existente grava a chave bbe:safari:v1 por jogador, tipo e recibo. O histórico usa a origem gemshop. A transação SQLite muda o pedido de PENDING para ACTIVE ou DECLINED e aplica todos os efeitos pagos. ACTIVE registra que houve entrega. A validade é determinada por boosters.expires.

As duas bases têm transações separadas. Falha antes do débito não cobra. Se o débito persistiu mas a entrega falhou, a cobrança pode ficar pendente de entrega. A recuperação consulta o recibo sem novo débito ao iniciar e a cada 600 ticks enquanto houver pendências. O prazo começa na entrega. Indisponibilidade mantém o pedido pendente. Em falha incerta de gravação JSON, a carteira bloqueia alterações até recuperação do estado durável. Não editar recibos ou trocar de backend durante reconciliação.

Para recuar, desabilitar novas compras de boosters, confirmar ausência de PENDING, deixar os prazos vigentes terminarem e preservar diário e carteira antes de restaurar os artefatos anteriores. Validar no jogo a tela, o retorno à expedição, a rotação, a troca de conexão, o Pix privado com dois jogadores de teste e a paridade com Vender Tudo antes de distribuir. A verificação com cliente gráfico e callback público de Pix continua pendente. O laboratório automatizado usa jogador simulado e carteira descartável.
