# Colisão regional com o cliente atual

## O que faz o NoCollision

Referência revisada no GitHub, revisão [9655db3](https://github.com/Nihilanthyc/NoCollision/tree/9655db3410f5c4809d2a1dd3b38a99ce27830649), licença [MIT](https://github.com/Nihilanthyc/NoCollision/blob/9655db3410f5c4809d2a1dd3b38a99ce27830649/LICENSE.txt). A licença pede que as cópias ou porções substanciais mantenham os avisos de direitos e permissão. Esta implementação é independente, sem código ou binário do mod externo.

- [NoCollisionTeams](https://github.com/Nihilanthyc/NoCollision/blob/9655db3410f5c4809d2a1dd3b38a99ce27830649/src/main/java/me/nihilanth/nocollision/team/NoCollisionTeams.java) cria uma equipe global no scoreboard real com colisão NEVER, friendly fire ativo e invisíveis aliados ocultos. Todos os conectados são colocados nela. Quando a opção é revertida, remove os membros atuais sem restaurar a equipe de origem. O inicializador chama a atualização ao conectar e ao mudar de mundo.
- [Mixins](https://github.com/Nihilanthyc/NoCollision/tree/9655db3410f5c4809d2a1dd3b38a99ce27830649/src/main/java/me/nihilanth/nocollision/mixin) interceptam o contato, o impulso e, separadamente, sufocamento por aglomeração de tipos selecionados. O mod usa Yarn 1.21.10+build.3. Os nomes de Mojang em 1.21.1 são Entity.canCollideWith, Entity.push(Entity) e LivingEntity.hurt(DamageSource,float). Este último não recebe o ServerWorld adicional da 1.21.10. Team de Yarn corresponde a PlayerTeam, e addScoreHolderToTeam a Scoreboard.addPlayerToTeam. O descritor de push com três doubles é outro mecanismo e fica intacto.
- O Essentials já cancela push(Entity) no servidor. Só isso deixou os clientes enviarem movimento aceito de até 0,49 bloco no limite. Alterar canCollideWith no servidor não altera a lista local de EntitySelector.pushableBy. Na 1.21.1 o filtro nativo consulta a equipe das duas entidades, mas o empurrão previsto afeta o jogador local. NEVER global também tirou a colisão com um porco e continuou bloqueando fora. Não importamos a regra de aglomeração ou qualquer regra extra de dano.

## Como habilitar

Use o arquivo e os comandos descritos em [regions.md](regions.md). Para uma região com noPush ativo, acrescente na mesma entrada:

```yaml
    noPush: true
    nativeCollision: true
```

Não duplique a chave noPush. Sem nativeCollision o comportamento da candidata 1618 é mantido. Para reverter somente a parte de previsão nativa, use nativeCollision: false e /bbe modules reload regions. Para desligar toda a proteção de contato da entrada configure noPush: false. A opção não é aplicada em regiões que perderam por prioridade. Não instale NoCollision ou BigMonCraft Spawn junto. A implementação está apenas no Essentials Fabric. Um Addons anterior pode permanecer instalado. Se o cliente já anuncia o canal de regiões da candidata 1618, ele continua usando esse canal em vez da alternativa nativa.

## Estratégia e limites

Cada conexão acompanha os pacotes de equipe vanilla e TAB e guarda os últimos parâmetros recebidos. Quando a região efetiva de um jogador muda, o servidor recalcula quais pares precisam do filtro por dimensão. A atualização de metadados é específica da conexão, sem escrever no scoreboard do servidor. Para um adversário em uma equipe diferente, somente a representação da equipe remota recebe NEVER. O jogador local continua colidindo com mobs. Para colegas da mesma equipe a regra pushOwnTeam da 1.21.1 suprime o impulso entre aliados. A mudança é revertida conforme o valor mais recente da equipe de origem. Prefixos, sufixos, visibilidade, cor e opções seguem o último pacote de origem.

Um alvo sem equipe na visão do cliente entra temporariamente em uma equipe local à conexão. Esse recurso pode mudar a ordenação de entradas sem equipe no TAB. Uma associação real ou virtual enviada pelo servidor prevalece. A entrada local do próprio jogador não é transferida. A equipe temporária não é gravada nem usada para permissões.

Se uma equipe contém outros membros que não devem receber a regra, incluindo mobs ou entradas offline, a visão ignora essa equipe inteira e restaura sua configuração. O diagnóstico de regiões informa o total de equipes mistas ignoradas, contado por visão. Isso prioriza não suprimir colisões externas. Não há garantia de proteção para os pares ignorados. A transição depende de receber uma atualização do servidor. Um contato ocorrido antes da chegada desse pacote pode produzir impulso e o módulo não corrige movimento retroativamente. Não equivale a filtrar localmente os pares a cada tick. Nenhum filtro desativa ataques ou a movimentação voluntária.

## Validação da candidata 1.0.2.6-regions.native+build.1619

Dois clientes Fabric 1.21.1 com FTB, sem Addons e sem filtro de contato, em Xvfb isolado. Servidor de laboratório com FTB Chunks e Teams, LuckPerms, Essentials e BigBangFishing 0.3.5. Usamos um claim de teste com píer e água. O mundo de produção não foi iniciado.

- Distância inicial de 0,30 bloco no píer e de 0,25 na borda mantida nas coordenadas dos dois jogadores no servidor. As posições invertidas também ficaram estáveis. Na borda o F3 do primeiro cliente mostrou X = −15,900, igual ao servidor. Essa amostra não mede cada quadro durante a travessia.
- Entrada em equipe existente, mudança de prefixo e cor, aliados e saída de equipe mantiveram a proteção. O primeiro jogador continuou na equipe real. A distância de 0,30 se manteve após reconexão do segundo.
- Um porco deslocou o jogador em 0,60 bloco dentro. Fora, a separação dos jogadores passou de 0,30 para 0,74. Ao desativar a região por recarga passou de 0,30 para 0,81. Após restaurar a regra ficou em 0,30.
- Sete testes automatizados de regiões passaram, incluindo equipe mista, atualização e restauração dos metadados e transição de jogador sem equipe para equipe existente.
- TAB do Essentials ativo com avisos de reflexão para nome e ordenação. Faltam conferir a apresentação e a ordem no pack final com Cobblemon e medir travessias com latência. Contatos imóveis e reposicionamentos por comando não reproduzem esse último cenário. A pesca AFK foi simulada no protótipo anterior. Não houve outra sessão de pesca automática neste ensaio.
- Evidências locais em bmc-spawn-claims/native.log, native-server.log, capturas native-*.png e nativetest.log.
