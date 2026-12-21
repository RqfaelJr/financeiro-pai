# BO e BF — Desenho (Fase 3)

Fontes: Manual, Seção 2.2.1 (BO e BF), 5.4 (demonstrativos espelhados no MCASP, periodicidade) e as abas
`BO_Balanco_Orcamentario` e `BF_Balanco_Financeiro` da planilha (versão 1.7, 15/12/2026), cuja estrutura de linhas
o sistema espelha.

## Decisões (16/12/2026)

- **Receita da folha = bruto do contracheque** em 4.1.1.0x (passo a passo da 1.1.3.01 no Manual). Plano de saúde,
  previdência e consignados saem da transitória. A previsão na planilha (hoje o líquido) deve subir para o bruto.
- **Parcela cheia na linha 4.1 do BO** (juros + amortização), como na planilha. A linha 3.1 Juros recebe só juros
  fora de parcela (IOF, tarifas, encargos lançados à mão em 3.6.2.x).
- **Aporte próprio de previdência (1.2.x) na linha 4.3 Investimentos / Formação de Reserva**, não em despesa
  corrente.
- **Empenhada = liquidada = paga = realizada**: o sistema tem data única de competência (Manual 5.4), então as três
  colunas do Quadro II repetem o realizado. Ficam no relatório para manter o layout do MCASP.
- **VA fora do BO e do BF**: contas com regime `BENEFICIO_VA` (1.1.2.01 e 3.2.2.01) não entram no orçamento em espécie
  (Manual, Nota 1 e Nota 7); o caixa do BF é só 1.1.1.x.
- **Deságio fora**: lançamentos `AJUSTE_CONTRATO` (desconto obtido em acordo, D passivo / C 4.3.2.01) não são receita
  nem amortização orçamentária; abertura também não.
- **Estorno segue a origem do estornado**: o estorno de um pagamento de parcela desconta da linha de parcelas.

## BO — `GET /api/v1/relatorios/bo?periodicidade=MES|TRIMESTRE|ANO&ano=&periodo=&titularidade=`

Previsão/dotação do período = soma dos meses do período nos itens do orçamento (e nas parcelas derivadas dos
contratos). **Inicial** = atualizada − Σ(valorNovo − valorAnterior) das alterações orçamentárias daqueles meses;
**atualizada** = valores atuais dos itens. Titularidade filtra itens, contratos e lançamentos.

Quadro I — Receitas (previsão inicial, atualizada, realizada, saldo a realizar):

| Linha | Previsão | Realizado |
|---|---|---|
| 1.1 Remuneração do Trabalho | itens em 4.1.x | créditos − débitos em 4.1.x |
| 1.2 Receitas Patrimoniais / Rendimentos | itens em 4.3.x | idem 4.3.x (sem ajuste de contrato) |
| 1.3 Outras Receitas Correntes / Renda Extra | itens em 4.2.x | idem 4.2.x |
| 2.1 Operações de Crédito | 0 (Norma 1) | entrada de caixa (1.1.1.x) contra passivo 2.x |
| 2.2 Alienação de Bens / Resgates | 0 | entrada de caixa contra 1.2.x |

Quadro II — Despesas (dotação inicial, atualizada, empenhada, liquidada, paga, saldo da dotação):

| Linha | Dotação | Realizado |
|---|---|---|
| 3.1 Juros e Encargos da Dívida | itens em 3.6.2.x | débitos − créditos em 3.6.2.x fora de pagamento de parcela |
| 3.2 Obrigações / Pensões | itens em 3.2.1.x | idem 3.2.1.x |
| 3.3 Outras Despesas Correntes | demais itens da classe 3 (sem VA) | demais contas da classe 3 (sem VA) |
| 4.1 Amortização — Parcelas Contratuais | parcelas derivadas dos contratos | pagamentos de parcela, até o valor da parcela do contrato |
| 4.2 Amortização — Extraordinária (Avalanche) | 0 | excesso do pagamento sobre a parcela + débitos em passivo fora de pagamento de parcela, ajuste e abertura |
| 4.3 Investimentos / Formação de Reserva | itens em 1.2.x | débitos − créditos em 1.2.x, sem abertura e sem contrapartida no PL (contrapartida patronal e rentabilidade, Nota 2.c) |

Totais: Receitas (I), Déficit (II) = max(0, III − I), Despesas (III), Superávit (IV) = max(0, I − III), por coluna;
**BALANCEADO** quando I + II = III + IV na coluna do realizado e na da previsão atualizada.

Quadro III — Indicadores: resultado orçamentário corrente (receitas correntes − despesas correntes realizadas),
resultado do período (I − III realizados), rigidez ((dotação atualizada das despesas exceto gastos variáveis e
investimentos + parcelas) ÷ previsão atualizada), execução da receita (I realizado ÷ previsto) e da despesa
(III realizado ÷ dotação).

## BF — `GET /api/v1/relatorios/bf?periodicidade=MES|TRIMESTRE|ANO&ano=&periodo=&titularidade=`

Colunas: período e período anterior (mês, trimestre ou ano imediatamente antes). Caixa = 1.1.1.x (Manual 5.4).

Cada lançamento que mexe no caixa tem um efeito líquido (débitos − créditos em 1.1.1.x); transferência entre contas
1.1.1.x se anula. O efeito é rateado entre as partidas **do outro lado** que não são caixa, na proporção dos valores
(o resto do arredondamento vai para a última), e cada parte é classificada pela conta de contrapartida:

| Ingressos | Contrapartida (crédito) |
|---|---|
| 1.1.1 Remuneração do Trabalho | 4.1.x ou 1.1.3.01 (líquido da folha) |
| 1.1.2 Receitas Patrimoniais | 4.3.x |
| 1.1.3 Outras Receitas Correntes / Renda Extra | 4.2.x |
| 1.2.1 Operações de Crédito | passivo 2.1/2.2 |
| 1.2.2 Alienação de Bens / Resgates | 1.2.x |
| 2 Transferências Recebidas (II) | PL 2.3.x |
| 3 Recebimentos Extraorçamentários (III) | qualquer outra (ex.: devolução lançada a crédito de despesa) |
| 4 Saldo do Período Anterior (IV) | saldo de 1.1.1.x no início (abertura incluída) |

| Dispêndios | Contrapartida (débito) |
|---|---|
| 5.1.1 Juros e Encargos | 3.6.2.x fora de pagamento de parcela |
| 5.1.2 Pensões Fixas | 3.2.1.x |
| 5.1.3 Outras Despesas Correntes | demais da classe 3 |
| 5.2.1 Amortização — Parcelas Contratuais | pagamento de parcela pelo caixa (juros + amortização), até a parcela |
| 5.2.2 Amortização — Extraordinária | excesso sobre a parcela e demais débitos em passivo |
| 5.2.3 Investimentos / Formação de Reserva | 1.2.x |
| 6 Transferências Concedidas (VI) | PL 2.3.x |
| 7 Pagamentos Extraorçamentários (VII) | qualquer outra |
| 8 Saldo para o Período Seguinte (VIII) | saldo de 1.1.1.x no fim |

Parcelas descontadas em folha não passam pelo caixa: entram no BO (4.1), não no BF. **EQUILIBRADO** quando
I + II + III + IV = V + VI + VII + VIII. Indicadores: variação líquida de caixa (VIII − IV), comprometimento da renda
((5.2.1 + 5.1.2) ÷ I), autonomia (VIII ÷ V).

## Fora deste passo

DFC (conciliada com o BF), indicadores de capacidade de amortização extraordinária e a dupla ótica do gás (provisão
× desembolso). Compra parcelada no cartão depois da carga conta a despesa na compra e de novo como parcela no BO —
tratar quando aparecer o primeiro caso real.
