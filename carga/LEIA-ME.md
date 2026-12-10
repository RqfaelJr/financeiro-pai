# Pacote de carga de 01/01/2027

`pacote-carga-inicial-2027.json` é o pacote que vai ao banco na virada. Ele parte do export do protótipo
(`financeiro/src/test/resources/carga/pacote-carga-inicial-2027.json`, mantido intacto como fixture dos testes)
com as correções abaixo para alinhá-lo ao Manual (Anexo I):

- **Sem lançamentos de janeiro** (`lancamentosIniciais` vazio): a folha e as despesas entram quando acontecerem.
- **1.1.1.01 e 1.1.2.01 com R$ 1,00 provisório** (Nota 1): trocar pelos saldos da virada na tela de saldo inicial.
- **Contas que faltavam:** 1.1.3.01 Folha de Pagamento a Liquidar (Conta Transitória) e 4.3.2.01 Descontos Obtidos em Acordos.
- **3.1.1.01** renomeada para "Pensões Fixas Obrigatórias", referência R$ 366,24/mês (pensão da Ju zerada em 2027 — Nota 7).
- **3.4.2.01** renomeada para "Saúde, Odontologia e Medicamentos", titularidade COMUM, referência R$ 1.383,33/mês (Nota 7).
- **3.4.1.02** referência R$ 400,00/mês (jan–abr/2027 — Nota 7).
- **Inventário refeito pela planilha** (aba 1_Inventario_Dividas, 10/12/2026): 12 contratos no lugar dos 8 do protótipo
  (os 2 consignados BB e os 3 empréstimos Fusesc separados; Crédito Salário com parcela R$ 524,22 e 46 parcelas;
  Renegociação BB R$ 60.861,13 a 1,48% em 80 parcelas). `formaDebito` marca o desconto em folha. O Nubank (saldo zero)
  fica sem contrato até haver fatura.

O teste `PacoteCargaRealTest` importa este arquivo e confere que o BP de abertura fecha em todas as visões.

## Pendente antes da carga

Regra (decidida em 09/12/2026): o passivo registra o **saldo devedor principal do extrato**, nunca a soma das parcelas.

- **DIV-05 Consignado BB Marisa:** o saldo R$ 9.432,24 ainda é 12 × 786,02; trocar pelo saldo principal do extrato.
- Conferir no extrato os demais saldos e taxas antes de 01/01/2027 (Manual 5.4, item 6.a.iii). Os empréstimos Fusesc
  têm correção pelo INPC, que o sistema não modela: ajustar o saldo pelo extrato quando houver diferença.
