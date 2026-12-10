# Comparativo: Planilha × Sistema (10/12/2026)

Planilha: [Painel de Controle — Sistema de Controle Pessoal](https://docs.google.com/spreadsheets/d/1-Sdnxwul2ATJW7cyn6rt4e7nMGQbOcKubOOoiVyPGRM/edit)

## Aba por aba

| Aba da planilha | No sistema | Situação |
|---|---|---|
| 1_Inventario_Dividas | Contratos + ranking Avalanche | **Tem**, mas o pacote de carga diverge da planilha (ver abaixo) |
| Realizado (10 colunas) | Importação CSV "Aba Realizado" com de-para | **Tem** (a aba está vazia, só o cabeçalho) |
| BP_Balanco_Patrimonial | Relatório BP por titular, CP/LP pelos contratos | **Tem** — Circulante difere (ver abaixo) |
| — (não existe na planilha) | Balancete e Razão | **Só no sistema** |
| 6_Orcamento_Fluxo_Anual | — | **Falta** (Fase 2: `ItemOrcamento`/`AlteracaoOrcamentaria`) |
| 2_Fluxo_Financeiro (teto variável, Norma 1/3) | — | **Falta** (Fase 2: alertas Norma 3 e Norma 1) |
| 2_Fluxo_Financeiro (quarentena 48h, Norma 4) | — | **Falta** e não está no roteiro da Seção 5.4 |
| Dashboard (resumo + conformidade) | Painel com menu | **Parcial**: falta radar M/M+1/M+2 (Fase 2) e KPIs |
| 7_Projecao_Plurianual_AFO / _2027_2029 | — | **Falta** (Fase 3), com simulador LRF |
| BO, BF, DFC | — | **Falta** (Fase 3) |
| 3_Rotina_Pessoal, 4_Projetos_Futuros, 5_Rito_Revisao | — | **Fora do escopo** do sistema (Pilares 2 e 3, ritos) |

## Divergências de dados

### Inventário de dívidas (pacote de carga ≠ planilha)

A planilha tem 13 linhas; o pacote do protótipo tem 8. Os totais batem (R$ 334.841,18 e
R$ 4.857,64/mês), mas o pacote agrega e distorce contratos:

| Planilha | Saldo | Parcela | Taxa a.m. | Parcelas | Pacote de carga |
|---|---|---|---|---|---|
| BB 219535968 Crédito Salário | 7.513,19 | **524,22** | 6,81% | **46** | DIV-01: parcela 398,40, 24 parcelas (juros > parcela) |
| BB 213286840 Consignado | 6.590,70 | 115,57 | 1,62% | 140 | agregado em DIV-05 |
| BB 218971702 Consignado | 120.719,23 | 2.102,70 | 1,50% | 144 | agregado em DIV-05 |
| Fusesc 3144009 | 28.065,59 | 744,86 | 0,753% + INPC | 53 | agregado em DIV-05 |
| Fusesc 31446550 | 6.343,11 | 166,11 | 0,753% + INPC | 54 | agregado em DIV-05 |
| Fusesc 3181817 | 20.779,15 | 418,16 | 0,753% + INPC | 80 | agregado em DIV-05 |
| BB 99310209 Renegociação | **60.861,13** | 1.390,90 (mai/27) | **1,48%** | **80** | DIV-03: 68.250,00, 2,19%, 60 parcelas |
| Consignado BB Marisa | 9.432,24 | 786,02 | 1,60% | 12 | DIV-04: igual, taxa 1,79% |
| Magalu (fatura 20/12) | 1.201,72 | — | 0% | 1 | DIV-02: taxa 5,45% |
| Nubank | 0,00 | — | — | — | ausente |
| Cooperforte, PicPay, Novaverde | 73.335,12 | — | — | — | DIV-06 a 08: iguais |

DIV-05 (175.108,91) + DIV-03 (68.250,00) = 243.358,91 = os 5 consignados/Fusesc (182.497,78) + Renegociação (60.861,13).
Com os dados da planilha o Crédito Salário fecha: juros 511,65 < parcela 524,22.

Ainda inconsistente na própria planilha: Consignado Marisa com saldo = 12 × 786,02 (soma nominal) e taxa 1,60%.

### Passivo Circulante

Planilha: R$ 132.828,52 = 12 × 4.857,64 + Magalu + atrasados (ignora as 8 parcelas da Renegociação BB em 2027).
Sistema: R$ 143.955,72 — inclui mai–dez/2027 da Renegociação (8 × 1.390,90 = 11.127,20), como manda a Seção 5.4.

### Receitas 2027

- Planilha: R$ 128.446,96/ano — Rafael R$ 6.452,08/mês líquido (bruto − INSS − IRRF) + Marisa R$ 2.600 + **Venda VR Marisa R$ 700/mês** + extras.
- Manual (2.2.1): R$ 119.145,28/ano com Rafael R$ 6.376,94 (5.220 + 794,04 + 362,90) e sem Venda VR. A tabela 5.3.1 do manual já usa R$ 128.446,96.
- Impacto: o lançamento da folha (Anexo I, A1.3 item 8) precisa ser revisto para o salário de R$ 6.452,08.

### Outros pontos da planilha

- Norma 3: teto variável de R$ 400/semana e R$ 1.600/mês, mas as linhas de gastos variáveis do orçamento estão zeradas ("a definir").
- Norma 4: valor de corte de R$ 150 (o manual diz R$ 0,00).
- O orçamento tem várias rubricas por conta (ex.: 4.2.1.01 = 13º, PLR, FGTS, Venda VR; 2.1.1.01 = um item por contrato): o `ItemOrcamento` da Fase 2 precisa aceitar N itens por conta.
- 7_Projecao: duas abas de projeção; notas contraditórias (Marisa R$ 500 × R$ 200/mês; "déficit de R$ 656,49" desatualizado).
- 3_Rotina_Pessoal, célula O40: texto solto ("]]} DISTRICT}# Approved Execution Plan").
