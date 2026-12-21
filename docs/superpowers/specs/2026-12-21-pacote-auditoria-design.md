# Pacote de Auditoria — Desenho (Fase 3)

Fontes: Manual, Seção 5.4 item 6.b (exportação padronizada de conferência e auditoria: balancete analítico,
demonstrativos fechados com flags de validação, Diário/Razão e Previsto × Realizado por conta e mês), Frente 3 do Rito
(auditoria cruzada de Balancete, BP, BO, BF, DFC e DRE) e item 4 da 5.4 (menu "Importação / Exportação").

## Para que serve

Levar o exercício para conferência e análise externa (Excel, IA) num pacote único: todos os demonstrativos com os
selos de validação, o diário completo e o comparativo previsto × realizado por conta e mês para achar desvios.

## Abordagens

- **Tabelas simples e uniformes (escolhida em 21/12/2026):** uma linha por registro, colunas nomeadas, um CSV por parte.
- CSVs no layout das abas da planilha: só valeria para colar de volta na planilha, que não é o uso.

## Decisões (21/12/2026)

- Período = exercício inteiro (01/01 a 31/12); BP em 31/12; DRE, BO, BF e DFC com periodicidade ANO. Titularidade
  opcional (vazia ou CONSOLIDADO = consolidado), aplicada a todas as partes.
- Inclui a DRE (Frente 3) e a Projeção AFO com as premissas gravadas.
- CSV: separador `;`, UTF-8 com BOM, decimal com vírgula e sem separador de milhar, datas ISO (AAAA-MM-DD), texto entre
  aspas quando tiver `;`, aspas ou quebra de linha (aspas internas duplicadas). Valores nulos = célula vazia.
- Os relatórios do pacote são os mesmos dos endpoints existentes (sem regra nova), exceto o Previsto × Realizado.

## Previsto × Realizado por conta e mês

Uma linha por conta e mês (1–12) para toda conta com previsto ou realizado diferente de zero no ano (as 12 linhas da
conta). Colunas: codigoConta, tituloConta, mes, previsto, realizado, desvio (= realizado − previsto).

- **Previsto:** valores atuais (dotação atualizada) dos itens do orçamento da conta no mês, mais as parcelas derivadas
  dos contratos (`parcelasDerivadas`) na conta do contrato. Contas de regime BENEFICIO_VA fora.
- **Realizado** (mesmas regras do BO): abertura e ajustes de contrato fora; VA fora; estorno com sinal trocado.
  Pagamento de parcela conta cheio (juros + amortização) na conta do contrato, e seus juros não entram em 3.6.2.
  Demais partidas: classe 4 = créditos − débitos; classes 3, 1.2 e 2 = débitos − créditos; 1.2 em lançamento com PL
  (contrapartida patronal, rentabilidade) fora.

## API

- `GET /api/v1/exportacao/pacote-auditoria?exercicio=2027&titularidade=` → JSON: exercicio, titularidade, geradoEm,
  inicio, fim, validacoes, balancete, bp, dre, bo, bf, dfc, diario, previstoRealizado, projecaoAfo.
- `GET /api/v1/exportacao/pacote-auditoria/{arquivo}.csv?…` com arquivo em validacoes, balancete, bp, dre, bo, bf, dfc,
  diario, previsto-realizado, projecao-afo (outro nome → 404).
- `GET /api/v1/exportacao/pacote-auditoria.zip?…` → os 10 CSVs com esses nomes.

**Validações:** uma linha por selo — balancete (débitos = créditos), bp (equilibrado), bo (balanceado), bf
(equilibrado), dfc (conciliado) — com colunas relatorio, indicador, ok.

**Diário:** uma linha por partida: lancamentoId, data, historico, titularidade, origem, estornoDeId, codigoConta,
tituloConta, natureza, valor, contratoId; ordem por data, lançamento e partida.

**Demonstrativos em CSV:** colunas quadro, referencia, titulo, nivel e as colunas de valor do relatório (ex.: BO
receitas: previsaoInicial, previsaoAtualizada, realizada, saldo); linhas de total e selos incluídos como linhas.

## Tela

Card "Exportação" na página de Importação (menu renomeado "Importação / Exportação"): exercício, titularidade e botões
Baixar JSON, Baixar ZIP e um link por CSV.

## Fica a critério de quem implementa

Classes e pacote Java, colunas exatas de cada demonstrativo (seguir os nomes dos campos dos responses), layout do card.
