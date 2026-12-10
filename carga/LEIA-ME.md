# Pacote de carga de 01/01/2027

`pacote-carga-inicial-2027.json` é o **modelo** do pacote da virada, com valores fictícios onde o dado real ainda não
existe. Para a carga real, copie-o para `pacote-carga-inicial-2027-real.json` (ignorado pelo Git), preencha os valores
reais e importe direto no sistema: o arquivo real nunca vai para o GitHub (repositório público).

O modelo parte do export do protótipo
(`financeiro/src/test/resources/carga/pacote-carga-inicial-2027.json`, mantido intacto como fixture dos testes)
com as correções abaixo para alinhá-lo ao Manual (Anexo I):

- **Sem lançamentos de janeiro** (`lancamentosIniciais` vazio): a folha e as despesas entram quando acontecerem.
- **Contas que faltavam:** 1.1.3.01 Folha de Pagamento a Liquidar (Conta Transitória) e 4.3.2.01 Descontos Obtidos em Acordos.
- **3.1.1.01** renomeada para "Pensões Fixas Obrigatórias", referência R$ 366,24/mês (pensão da Ju zerada em 2027 — Nota 7).
- **3.4.2.01** renomeada para "Saúde, Odontologia e Medicamentos", titularidade COMUM, referência R$ 1.383,33/mês (Nota 7).
- **3.4.1.02** referência R$ 400,00/mês (jan–abr/2027 — Nota 7).
- **Inventário refeito pela planilha** (aba 1_Inventario_Dividas, 10/12/2026): 12 contratos no lugar dos 8 do protótipo
  (os 2 consignados BB e os 3 empréstimos Fusesc separados; Crédito Salário com parcela R$ 524,22 e 46 parcelas;
  Renegociação BB R$ 60.861,13 a 1,48% em 80 parcelas). `formaDebito` marca o desconto em folha. O Nubank (saldo zero)
  fica sem contrato até haver fatura.

- **Contas de gasto variável (Norma 3, "Separação de Contas"):** 3.2.1.02 Transporte, 3.3.2.03 Alimentação, 3.4.1.03 Lazer e
  3.4.2.03 Farmácia, com `"gastoVariavel": true`. Só o que é lançado nelas consome o teto do mês. Na planilha, as linhas da
  seção 4 (Gastos Variáveis) da aba 6_Orcamento_Fluxo_Anual devem usar esses códigos na coluna A.

O teste `PacoteCargaRealTest` importa este arquivo e confere que o BP de abertura fecha em todas as visões.

## Valores fictícios a substituir antes da carga

Regra (decidida em 09/12/2026): o passivo registra o **saldo devedor principal do extrato**, nunca a soma das parcelas.
Enquanto os dados reais não chegam, estes valores são fictícios (coerentes, mas inventados):

| Item | Valor fictício | Critério | Trocar por |
|---|---|---|---|
| 1.1.1.01 Banco do Brasil — Conta Corrente | R$ 1.500,00 | estimativa | saldo do extrato em 31/12/2026 |
| 1.1.2.01 Cartão Vale Alimentação | R$ 600,00 | estimativa | saldo do cartão VA em 31/12/2026 |
| DIV-05 Consignado BB Marisa (e 2.1.1.02) | R$ 8.520,35 | valor presente de 12 × 786,02 a 1,60% a.m. | saldo principal do extrato |

Com eles: Ativo R$ 394.200,93, Passivo R$ 333.929,29, PL R$ 60.271,64 (o teste `PacoteCargaRealTest` acompanha esses números).
Saldos de BB e VA podem ser trocados depois pela tela de saldo inicial enquanto janeiro/2027 estiver aberto.

Conferir também no extrato os demais saldos e taxas (Manual 5.4, item 6.a.iii). Os empréstimos Fusesc têm correção pelo
INPC, que o sistema não modela: ajustar o saldo pelo extrato quando houver diferença.
