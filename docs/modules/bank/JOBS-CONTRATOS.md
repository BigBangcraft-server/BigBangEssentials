# Política dos contratos de Jobs

Em `world/serverconfig/bigbangessentials/jobs/global.json`, a seção opcional `contracts` controla o acesso aos contratos e a emissão direta de coins. Exemplo para uma temporada que concede acesso progressivo.

```json
{
  "contracts": {
    "coin-rewards-enabled": false,
    "required-permission": "bigbangessentials.jobs.contracts"
  }
}
```

Acrescente a seção ao JSON existente e recarregue o Jobs ou reinicie. Conceda o nó escolhido ao grupo que pode usar contratos e aos grupos que herdam suas permissões. Para uma temporada com acesso a partir de Aprendiz, conceda o nó ao Aprendiz e faça os ranks posteriores herdarem essa permissão. O mesmo nó governa o comando, a geração, o progresso e o resgate. As demais ações dos Jobs continuam usando suas permissões e recompensas próprias.

Quando `coin-rewards-enabled` vale `false`, o gerador grava zero coins nos contratos que criar. O resgate aplica a política ativa também aos snapshots gravados anteriormente e preserva XP, fragmentos e chaves previstas. O contrato passa uma única vez de concluído para resgatado. O ponto de integração usado pela Jornada continua sendo o retorno bem-sucedido de `JobContractService.claimContract`.

Um servidor sem a seção conserva a emissão padrão e o acesso original da raiz de Jobs. Restaurar a política anterior aplica os valores armazenados aos contratos ainda disponíveis para resgate. Contratos criados durante a política zero conservam o valor gravado.
