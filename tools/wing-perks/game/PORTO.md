# Ensaio integrado do Porto

## Compatibilidade da janela

O HML20 exige o Essentials 1641 e o Safári 0.1.4. O validador abaixo confere os sete IDs e hashes de servidor e o conteúdo do Technic 1.0.15, incluindo a identidade do Addons Porto 0.8.18+porto.vitrine.1 apesar do nome externo antigo. Usar sobre cópias locais da entrega.

    python3 -B tools/wing-perks/game/check-pair.py "$STAGE/mods" "$TECHNIC_ZIP"

Conferência estática aprovada com o staging HML20. O inventário de 240 IDs externos, banco, exclusão de ranking, regras e versão efetivamente carregada ainda precisam ser confirmados pelo próprio servidor na rodada com jogador. A evidência do boot sem jogador não cobre a janela real.

## Candidato de laboratório 1661

SHA-256 558a0695ed9bef7f953e5a5b025be0a8a4f3529f356c71f1b2a7abda5a5542e3. Inclui b91c0c6b, opções de faixas naturais e filtro por asa. O 1651 e o 1661 não correspondem ao hash de Essentials aceito pelo HML20. Não instalar isoladamente. Para homologar o novo conjunto, o integrador deve validar uma versão do Skills com o novo hash e o conjunto completo. Preservar as proteções de inventário e os recibos.

O arquivo personal.args é um argumento de JVM para o 1661 e não funciona nos builds anteriores. No laboratório isolado usar antes de -jar, com um UUID fictício já excluído do ranking e o caminho absoluto do arquivo.

    -Dbigbangessentials.wings.trialPlayer=<UUID>
    @/caminho/personal.args

O arquivo seleciona 01, 03 e 05 a 15. Para testar uma única asa usar, por exemplo, -Dbigbangessentials.wings.trialWings=wing_07 no lugar do arquivo. A lista vazia desliga todas. Um ID inválido ou repetido invalida a configuração. Omitir a lista preserva o comportamento anterior e permite os quinze modelos no ensaio individual. Para desligar o ensaio retirar trialPlayer. O filtro só restringe os benefícios, preserva o visual, não cria recibos e não altera o preço de 50 gemas.

Continuam obrigatórios PvP desligado, um jogador nos ensaios pessoais, vitrine e vendas desligadas, recibo confirmado, seleção atual e checagens de região e atividade. A configuração não autoriza benefícios comerciais ou simultâneos para a população do servidor. As decisões por modelo estão na [matriz de jogo](README.md). GO local nos treze conectores do 1641. GO de produção pendente para todos.

## Critérios ainda abertos

- Usar o cliente 1.0.15 no mundo isolado, reconectar sem /asas e medir o efeito após a espera. Confirmar visual e atributo da asa, depois remoção ao desativar.
- Comparar deslocamento por tick em natação sustentada, mesma pista e sem encantamentos. A eficiência sincronizada do teste anterior prova somente o atributo.
- Em encontro natural atribuído ao dono, registrar lançamento comum, taxa do evento e resultado do jogo. Registrar vitória selvagem solo real, XP antes e depois e ausência de crédito duplicado. Não publicar eventos manualmente nessa rodada.
- Cruzar a borda da região FTB de teste, conferir retirada do efeito, pausa e retorno. Conferir recusa do UUID no Leaderboards e ausência de linha no ranking. Repetir com acesso à atividade pelo módulo que pertence ao conjunto.
- Rodar com uma única reserva do laboratório e pelo menos 13 GiB disponíveis, sem outra sessão de Minecraft e após a confirmação de término da implantação. Preservar autenticação, encaminhamento do proxy e catálogo do Skills.
