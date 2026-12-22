# Planejamento financeiro por moradores

## Objetivo
A área financeira deve funcionar com residências de 1, 2, 3, 4 ou mais moradores. A estrutura de dados não deve impor um limite fixo de pessoas; os limites comerciais de cada plano continuam sendo controlados separadamente pelo sistema de planos e convites.

## Dados registrados
- Cada morador registra sua renda mensal recebida (valor de referência, que não será automaticamente tratado como dinheiro disponível para a casa).
- Cada morador informa o valor que pretende disponibilizar para as despesas da residência depois de pagar suas contas pessoais. Esse valor pode ser menor que a renda recebida.
- Exemplo: renda recebida de R$ 3.500, contas pessoais de R$ 1.500 e valor disponível para a casa de R$ 2.000.
- A residência consulta a soma dos valores efetivamente disponibilizados, separadamente da soma das rendas recebidas.
- Os modelos de divisão que usam proporção devem calcular a participação com base no valor disponibilizado por cada morador, nunca no salário total.
- As despesas continuam sendo registradas uma única vez na residência.
- Cada despesa pode receber alocações individuais em valores monetários, permitindo registrar quem assume aquela conta e quanto.
- As configurações de divisão ficam vinculadas à residência e podem guardar regras personalizadas sem apagar o histórico anterior.

## Plano gratuito e Premium
- O modelo gratuito permanece com a chave técnica `assigned_bills`, correspondente ao comportamento já existente: cada pessoa assume contas específicas.
- As demais opções de divisão não devem ser renomeadas nem recriadas. A lista original de cinco modelos precisa ser recuperada antes de implementar os rótulos e a seleção visual.
- A alteração de modelo deve respeitar o plano Casal/Família no banco, não apenas esconder controles na interface.
- Os valores de renda e alocação são armazenados em centavos (BRL), evitando erros de arredondamento.

## Segurança
- Cada morador pode criar, alterar ou remover apenas seu próprio perfil de renda.
- Integrantes ativos da residência podem consultar os perfis financeiros compartilhados.
- As alocações de despesas são limitadas a despesas da mesma residência por políticas RLS.
- Regras Premium são verificadas no banco para impedir que o plano Individual altere a chave de divisão gratuita.

## Próximas etapas de interface
1. Exibir renda líquida de cada morador e total consolidado.
2. Permitir edição individual da própria renda.
3. Exibir, em cada despesa, quem assume o valor e quanto cabe a cada pessoa.
4. Integrar a seleção dos cinco modelos originais, depois de recuperar seus nomes e regras exatas.
5. Preservar histórico e mostrar diferenças quando a residência mudar o modelo de divisão.

## Rotina
O botão de conclusão de hábito é alternável: ao tocar em “Feito” novamente, o app remove a conclusão do usuário no dia atual e atualiza o estado compartilhado. Uma conclusão feita por outro morador não deve ser apagada.


## Vagas, upgrades e acessos adicionais
- O plano Gratuito deve ser um produto individual completo e útil para uma única pessoa. A cobrança começa quando o usuário precisa ampliar o uso para incluir outros moradores.
- O plano Casal inclui até 2 moradores; o plano Família inclui até 4 moradores.
- Vagas adicionais compradas separadamente são permanentes e cumulativas. A troca ou upgrade de plano não pode apagar, substituir, consumir ou cobrar novamente por uma vaga adicional já adquirida.
- A capacidade total é calculada somando as vagas incluídas no plano atual às vagas adicionais já compradas.
- Exemplo obrigatório: uma conta no plano Casal (2 vagas) compra uma vaga adicional e passa a ter 3. Se depois fizer upgrade para Família (4 vagas), mantém a vaga adicional, totalizando 5 vagas.
- O sistema deve manter o histórico de compras e a origem de cada vaga, separando vagas incluídas no plano das vagas adicionais adquiridas. Downgrade ou troca de plano também não deve remover vagas adicionais.
- O limite de moradores é uma regra comercial de acesso, separada do modelo de dados, que deve continuar suportando residências com mais de 4 moradores.
