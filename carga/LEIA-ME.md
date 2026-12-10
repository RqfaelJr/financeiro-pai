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

O teste `PacoteCargaRealTest` importa este arquivo e confere que o BP de abertura fecha em todas as visões.

## Pendente antes da carga

- Conferir no extrato os contratos do inventário: o DIV-01 (Crédito Salário BB) tem juros do mês maiores que a
  parcela, e vários saldos parecem ser a soma das parcelas em vez do saldo devedor (Manual 5.4, item 6.a.iii).
