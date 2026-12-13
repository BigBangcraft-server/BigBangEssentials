# Banco de CobbleDollars no Fabric

O banco converte CobbleDollars em coins do BigBangEssentials. O jogador pode consultar a cotação e o teto diário, escolher uma quantidade, conferir o valor final e confirmar pelo menu de baú vanilla. O recibo e o histórico pertencem ao UUID do jogador.

## Instalação

1. Em um servidor dedicado Fabric 1.21.1 com Java 21, troque o JAR do Essentials pelo JAR Fabric que inclui o banco. Mantenha uma versão do Essentials em `mods/`.
2. Instale CobbleDollars `2.0.0+Beta-6.1+1.21.1` e as dependências dele, incluindo Cobblemon e Fabric API. O Essentials pode carregar sem o provedor. O banco usa um menu vanilla, sem extensão do Essentials no cliente.
3. Configure `backend: DATABASE` em `economy.json` e habilite a economia e o banco de dados do Essentials. Alterações do backend da economia exigem reiniciar o servidor, pois o Essentials o seleciona na inicialização. SQLite e MySQL são backends da economia. O diário deste banco fica no mundo em SQLite. Use um único servidor com acesso de escrita a cada mundo.
4. Após a primeira execução, edite `<mundo ativo>/serverconfig/bigbangessentials/bank.json` e reinicie. A configuração inicial gera o arquivo com novas trocas desativadas.

```json
{
  "enabled": false,
  "coins_per_cobbledollar": "1.25",
  "min_cobbledollars": 1,
  "max_cobbledollars_per_exchange": 100,
  "daily_cobbledollars_limit": 300
}
```

Os valores acima servem para configuração inicial. O banco usa quantidades inteiras de CobbleDollars e arredonda os coins para baixo, na escala do backend da economia. O limite diário contabiliza CobbleDollars por UUID em `America/Sao_Paulo`. Cada cotação vale por até 90 segundos e expira na virada do dia. Trocas confirmadas e reservas pendentes contam para o limite do dia registrado. Uma pendência ativa bloqueia novas trocas da conta, inclusive depois da virada. Um cancelamento comprovadamente sem débito libera a reserva.

O Big Minecraft Addons é opcional. Em versão compatível, o banco chama `Missions.recordMilestone(player, "cambio")` depois de gravar sucesso. A tentativa é feita na thread do servidor, reaplicada no próximo login por evidência de recibo concluído e repetida enquanto a Jornada ainda não aceita o marco. O Addons decide se a missão está desbloqueada ou concluída e impede novo progresso para o mesmo marco.

## Permissões e comandos

| Permissão | Comandos e ações |
| --- | --- |
| `bigbangessentials.bank.use` | `/banco`, histórico próprio por menu ou `/banco historico [página]` |
| `bigbangessentials.bank.exchange` | Junto com `bank.use`, selecionar e confirmar uma troca. `/banco trocar <valor>` abre diretamente a confirmação |
| `bigbangessentials.bank.reconcile` | Comandos administrativos sob `/banco operacao`. O console também pode executá-los |

Conceda as permissões pelo backend configurado no Essentials. Para LuckPerms, use por exemplo `lp group default permission set bigbangessentials.bank.use true`. A permissão de conciliação é adequada à equipe que opera os saldos.

## Auditar e conciliar

Liste as operações com `banco operacao pendencias debito`, `banco operacao pendencias credito` ou `banco operacao pendencias aguardando`. Cada lista aceita página opcional. `banco operacao auditar <uuid> [página]` exibe histórico, UUID do jogador, saldos esperados, decisões de operação e recibos de coins.

| Estado | Comportamento após reinício |
| --- | --- |
| `INTENT` | Cancela a intenção, que ainda não havia preparado o débito |
| `DEBITING` | Passa a `DEBIT_REVIEW`, onde o UUID fica bloqueado |
| `DEBIT_REVIEW` | Aguarda uma decisão fundamentada sobre o débito |
| `DEBITED` | Consulta primeiro o recibo da chave original e conclui ou reenvia o mesmo crédito idempotente. Funciona com o jogador offline |
| `CREDIT_REVIEW` | Aguarda conferência do recibo da economia |
| `COMPLETED` e `CANCELLED` | Retém o histórico e libera a conta |

Em execução normal o adaptador confere o saldo em memória, força o salvamento do jogador, lê o saldo em NBT, atualiza o arquivo de conta e confere o saldo gravado. O CobbleDollars dessa versão só armazena saldos e pode receber lançamentos de outras atividades. Uma coincidência entre o saldo atual e o saldo esperado não identifica por si só um débito ocorrido antes de uma queda.

- Se a evidência independente comprovar débito, execute `banco operacao debito-comprovado <uuid> <referência da evidência>`. A decisão libera apenas o crédito idempotente já previsto.
- Se a evidência independente comprovar ausência de débito, execute `banco operacao debito-descartado <uuid> <referência da evidência>`. A decisão cancela a troca e libera a conta.
- Se o crédito tiver recibo persistido e compatível em `REJECTED`, corrija a causa e execute `banco operacao retomar-credito <uuid> <referência da evidência>`. A primeira chave é `bank:exchange:<uuid>`. Cada reenvio autorizado após rejeição persistida ganha um sufixo sequencial e guarda o recibo rejeitado na auditoria. Para resposta ausente ou erro transitório, o serviço continua consultando a mesma chave. Preserve operações sem evidência em conciliação. Evite depósitos ou estornos avulsos no mesmo recibo.

As operações, os estados e a auditoria ficam em `<mundo ativo>/serverconfig/bigbangessentials/bank.sqlite`. Os lançamentos de coin também aparecem em `bbe_economy_operations` com `source_module=bank` e referência igual ao UUID bancário. Faça backups consistentes do diário, banco do Essentials, arquivos de jogador e contas do CobbleDollars na mesma janela de parada. Restaurar apenas um lado pode reintroduzir saldos ou recibos anteriores. Para abrir cópias de diagnóstico, prefira somente leitura.

## Validação e rollback

```sh
./gradlew --max-workers=2 :fabric:test --tests '*BankLedgerTest' :fabric:remapJar
```

Em uma cópia dedicada, teste um UUID comum com saldo em CobbleDollars e zero em coins. Confira cotação, confirmação repetida, compra no mercado e os três registros de saldo. Repita a carga sem CobbleDollars e consulte a mensagem de indisponibilidade. Para recuperação, inicie uma troca em uma cópia descartável, interrompa depois do débito e verifique o estado que corresponde à última etapa comprobatória.

Para pausar novas trocas, defina `enabled: false` e reinicie. O diário e a conciliação ficam disponíveis, e débitos já comprovados continuam para o crédito. Antes de voltar para um JAR anterior, deixe o diário sem pendências e arquive um backup consistente. Troque o JAR durante a parada. Preserve `bank.sqlite` e os bancos e saldos atuais para reinstalar depois.
