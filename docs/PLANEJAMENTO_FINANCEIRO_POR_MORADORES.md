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
- Os cinco modelos oficiais e seus rótulos são: **Contas separadas** (cada pessoa assume contas específicas), **Caixa conjunto** (todos juntam a renda, pagam as despesas e dividem o saldo restante), **Divisão igual** (despesas repartidas igualmente), **Divisão proporcional** (contribuição conforme o valor disponibilizado por cada integrante, após as contas pessoais) e **Divisão personalizada** (valores ou percentuais próprios).
- O plano Gratuito mantém apenas Contas separadas e deve ser útil para uma pessoa. Os outros quatro modelos são Premium, liberados nos planos Casal e Família.
- A seleção dos modelos deve aparecer em cards na aba Finanças, com indicação clara do modelo ativo e bloqueio dos modelos Premium para o plano Gratuito.
- Uma área interna **Divisão das contas** permite selecionar uma despesa e configurar quanto cada integrante pagará. Divisão igual e proporcional oferecem cálculo sugerido; Divisão personalizada aceita valores em reais ou percentuais.
- A alteração de modelo deve respeitar o plano Casal/Família no banco, não apenas esconder controles na interface.
- Os valores de renda e alocação são armazenados em centavos (BRL), evitando erros de arredondamento.

## Segurança
- Cada morador pode criar, alterar ou remover apenas seu próprio perfil de renda.
- Integrantes ativos da residência podem consultar os perfis financeiros compartilhados.
- As alocações de despesas são limitadas a despesas da mesma residência por políticas RLS.
- Regras Premium são verificadas no banco para impedir que o plano Individual altere a chave de divisão gratuita.

## Regras operacionais da divisão
- Cada integrante informa renda mensal recebida e valor disponível para a casa. A divisão proporcional usa exclusivamente o valor disponível.
- A aba **Divisão das contas** salva alocações por despesa e integrante, em centavos de real.
- A soma das alocações de uma despesa deve corresponder exatamente ao valor total da despesa.
- Na divisão igual, o app sugere partes iguais e ajusta centavos residuais na última parte.
- Na divisão proporcional, o app sugere partes de acordo com os valores disponíveis e ajusta centavos residuais na última parte.
- Na divisão personalizada, o usuário pode definir valores em reais ou percentuais que somem 100%.
- No Caixa conjunto, o resumo mostra o total disponibilizado, as despesas registradas e o saldo estimado. O saldo é uma estimativa baseada nos lançamentos existentes.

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


## Experiência da área Finanças

A área deve ser organizada como um painel de controle, priorizando leitura rápida, ações diretas e pouca rolagem. Evitar formulários longos e controles repetidos. Agrupar conteúdo por finalidade e usar navegação interna para que o usuário não precise percorrer todos os lançamentos para encontrar configurações.

### Hierarquia da tela
1. **Visão geral** no topo: total de despesas registradas, valor em aberto e total disponibilizado para a residência.
2. **Gráfico de disponibilidade por morador** próximo ao resumo. Deve ser simples, legível e adequado ao plano Gratuito. O gráfico representa o valor que cada pessoa declarou poder disponibilizar, não o valor efetivamente pago.
3. **Relatório de colaboração** imediatamente próximo ao gráfico, acessível por um único botão. Abrir em uma janela de leitura simplificada, sem navegar para outra área.
4. **Organização financeira**: modelos de divisão e configuração das contas em área interna própria.
5. **Lançamentos e planejamento**: despesas, faturamento/limites e pagamentos agrupados, com formulários compactos e ações contextualizadas.

### Relatório de colaboração
- O relatório deve somar as alocações efetivamente salvas em cada despesa por integrante.
- Exibir valor colaborado e percentual do total distribuído.
- Não confundir disponibilidade declarada com contribuição registrada.
- Gratuito: resumo essencial por pessoa, total distribuído e percentual.
- Premium Casal/Família: além do resumo, exibir quantidade de despesas em que cada pessoa participou, disponibilidade declarada, diferença entre disponibilidade e divisão registrada e comparativos da residência.
- As análises Premium devem crescer de acordo com o número de integrantes, sem exibir gráficos vazios ou métricas sem significado quando houver poucos dados.
- Deixar claro quando uma despesa ainda não tem divisão salva. Não interpretar ausência de alocação como contribuição zero definitiva.

### Diretrizes de praticidade e visual
- Cards compactos com números principais em destaque e descrições curtas.
- Evitar colocar o mesmo total em vários pontos da tela.
- Ações principais visíveis sem rolagem longa; ações secundárias próximas ao conteúdo que alteram.
- Usar navegação interna por seções, mantendo contexto ao alternar entre visão geral, organização, lançamentos e planejamento.
- Relatórios devem abrir e fechar sem perder o estado ou a posição da tela.
- O gráfico deve usar valores reais disponíveis, ter legenda textual e continuar compreensível sem depender apenas de cores.
