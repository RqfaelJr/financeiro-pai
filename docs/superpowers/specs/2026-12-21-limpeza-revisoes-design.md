# Limpeza dos pendentes das revisões — Desenho curto

Pontos menores deixados pelas revisões da DFC, da Projeção AFO e do Pacote de Auditoria (21/12/2026). Aprovado em
21/12/2026, sem a nota de rodapé da DFC (texto do usuário, fica como está) e sem mudar o estorno de parcela pela parcela
atual do contrato (BF e DFC seguem iguais).

## Abordagem

Uma branch, uma tarefa por área, cada correção com teste que falha antes. Alternativa descartada: só documentar os
pontos — vários confundem o uso (realizado negativo, erro 500, NEUTRO virando APROVADO).

## Decisões

- **Previsto × realizado:** crédito em passivo com caixa (captação) e crédito em 1.2 com caixa (resgate) saem do
  `realizado` e vão para a coluna nova `entradaCapital`; `desvio` = realizado − previsto (sem a entrada de capital).
  Pagamento de parcela sem contrato vinculado conta cheio na conta de passivo debitada (o BO também
  conta a parcela inteira); `entradaCapital` é a última coluna do CSV.
- **DFC — parcela de cartão:** no pagamento de parcela, a parte do passivo segue o `classificacaoDfc` da conta do
  contrato: FINANCIAMENTO → 6.1/6.2 (como hoje); OPERACIONAL (cartão 2.1.2.x) → 2.2. Juros seguem em 2.3.
- **Parâmetros:** titularidade sem diferença de maiúsculas em todos os endpoints; desconhecida → 422
  `TITULARIDADE_INVALIDA`. Exercício fora de 2000–2100 na exportação e na projeção → 422 `EXERCICIO_INVALIDO`.
  Premissa: taxa ≥ 10 (1000%) ou amortização ≥ 10.000.000.000 → 422 `PREMISSA_INVALIDA`.
- **Exportação:** `?download=true` no JSON envia `Content-Disposition: attachment`; o card usa esse parâmetro, abre os
  links em aba nova e refaz os links a cada tecla (`input`). Cada CSV monta só a sua parte. CSV da projeção com colunas
  pelos anos (`a2027`, `a2028`, `a2029`). `TabelaCsv` lê records de qualquer pacote e recusa lista ou record numa célula.
- **Projeção AFO:** diagnóstico "SEM ORÇAMENTO" quando receitas e saídas são zero nos três anos; parcelas ordenadas por
  código da conta e id do contrato; simulador compara em centavos; o campo do mês mostra o valor usado; nota "média
  mensal no triênio" no Acumulado da necessidade mensal.
- **Spec da DFC:** o CONCILIADO confere as consultas de saldo (início, fim, titularidade, abertura), não a
  classificação.
- **Testes novos:** estorno de parcela em mês diferente (DFC); comprometimento nulo no JSON; CSVs de exercício vazio;
  previsto × realizado consolidado, com captação e resgate, e batendo com o BO.
