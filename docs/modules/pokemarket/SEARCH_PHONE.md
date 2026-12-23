# Busca no celular

O caminho Celular → PokéMarket → Abrir → Explorar anúncios usa o mesmo menu de /pokemarket. O servidor mantém filtros, ordem, histórico, preço, identidade da oferta e permissões. A busca mostra seis anúncios por página. O cliente pode rolar a lista sem perder os controles.

## Configuração

- O YAML de pokemarket_browse define os slots, o título e o texto dos anúncios. No título, o separador “ · ” permite mostrar o saldo em uma segunda linha. O template usa offer, variant, seller, shiny, level e perfect_ivs.
- Os IDs search, results, clear_filters, previous, back, next e apply identificam os controles. Mantenha esses IDs ao personalizar materiais, rótulos e posições. O editor pokemarket_filters mantém um rascunho até Aplicar. Voltar recupera a consulta original. O preço continua usando o chat.
- O servidor envia bma_role nos dados opcionais dos itens do canal service_v1. Ações e slots continuam sujeitos à sessão real. O cliente anterior ignora a dica e usa sua grade. Um cliente atualizado em servidor antigo continua usando o desenho anterior.
- A paginação usa COUNT(*) OVER() no banco do mercado. SQLite 3.46 foi exercitado em laboratório. Conferir suporte a funções de janela antes de atualizar outros bancos.
- As ações não reservam uma oferta ao abrir os detalhes ou revisar a compra. A confirmação usa o serviço de compra existente.

## Instalação e reversão

Guardar JARs e menus antes da troca. Aplicar somente o candidato Fabric do Essentials ao servidor e o candidato de cliente Addons ao modpack. O Addons de servidor permanece na versão integrada com filtro de saída. Ajustar menus personalizados manualmente. Os hashes conhecidos de browse, detail e species recebem backup antes da migração. O arquivo filters é criado se ausente.

Para voltar, restaurar o Essentials anterior e os YAML anteriores na mesma manutenção. Retirar o novo arquivo filters se ele foi criado pela atualização. Restaurar o cliente anterior se necessário. Não reverter o mapa, a Jornada, o RCT, o filtro de saída ou dados do mercado.
