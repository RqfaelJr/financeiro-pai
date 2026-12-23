# Pacote de carga de 01/01/2027

`pacote-carga-inicial-2027.json` é o **modelo** do pacote da virada, com valores fictícios onde o dado real ainda não
existe. Para a carga real, copie-o para `pacote-carga-inicial-2027-real.json` (ignorado pelo Git), preencha os valores
reais e importe direto no sistema: o arquivo real nunca vai para o GitHub (repositório público).

O modelo parte do export do protótipo
(`financeiro/src/test/resources/carga/pacote-carga-inicial-2027.json`, mantido intacto como fixture dos testes)
com as correções abaixo para alinhá-lo ao Manual (Anexo I):

- **Sem lançamentos de janeiro** (`lancamentosIniciais` vazio): a folha e as despesas entram quando acontecerem.
- **Contas que faltavam:** 1.1.3.01 Folha de Pagamento a Liquidar (Conta Transitória) e 4.3.2.01 Descontos Obtidos em Acordos.
- **Classe 3 reordenada pelo Anexo I (revisão de 10/12/2026, Nota 7):** grupos 3.1 Habitação, Utilidades e Comunicações,
  3.2 Obrigações Legais e Alimentação Básica, 3.3 Saúde, 3.4 Transporte e Mobilidade, 3.5 Manutenção Doméstica e PET e
  3.6 Despesas Pessoais, Lazer e Encargos, com os títulos oficiais do Anexo I. Entraram zeradas 3.1.1.01 Aluguel e
  Condomínio, 3.1.1.02 IPTU e Taxas Patrimoniais e 3.1.2.02 Água e Esgoto. Referências mensais da Nota 7: Pensões (3.2.1.01)
  R$ 366,24 (pensão da Ju zerada em 2027), Saúde, Odontologia e Medicamentos (3.3.1.02) R$ 1.383,33, Despesas Pessoais —
  Marisa (3.6.1.02) R$ 400,00 (jan–abr/2027).
- **Inventário refeito pela planilha** (aba 1_Inventario_Dividas, 10/12/2026): 12 contratos no lugar dos 8 do protótipo
  (os 2 consignados BB e os 3 empréstimos Fusesc separados; Crédito Salário com parcela R$ 524,22 e 46 parcelas;
  Renegociação BB R$ 60.861,13 a 1,48% em 80 parcelas). `formaDebito` marca o desconto em folha. O Nubank (saldo zero)
  fica sem contrato até haver fatura. Em 21/12/2026 saiu a fatura do Cartão Magalu (DIV-02, R$ 1.201,72, quitada em
  20/12), para o inventário bater com a aba 6 da planilha (POA v1.2): ficam **11 contratos**.
- **PCF v1.3 (22/12/2026):** saem as contas 2.1.2.02 (Nubank) e 2.1.2.03 (Magalu), recriadas se houver fatura; títulos
  "Cartão Vale Alimentação" (1.1.2.01) e "Previdência Privada (FUSESC)" (1.2.2.01); entram 1.1.5.01 Aplicações Financeiras
  — Recursos de Terceiros e 2.1.4.01 Depósitos e Valores de Terceiros a Restituir, em espelho. A 2.1.4.01 não é dívida:
  o saldo inicial vem do pacote (não de contrato), fica fora do orçamento e do Método Avalanche e, no BF, o dinheiro de
  terceiros que passa pelo banco é recebimento/pagamento extraorçamentário.

- **Contas de gasto variável (Norma 3, "Separação de Contas"):** 3.2.2.03 Alimentação & Supermercado, 3.3.2.01 Saúde
  Preventiva & Farmácia, 3.4.2.01 Transporte & Mobilidade e 3.6.1.03 Lazer & Diversos, com `"gastoVariavel": true`. Só o que é lançado nelas consome o teto do mês. Na planilha, as linhas da
  seção 4 (Gastos Variáveis) da aba 6_Orcamento_Fluxo_Anual devem usar esses códigos na coluna A.

O teste `PacoteCargaRealTest` importa este arquivo e confere que o BP de abertura fecha em todas as visões.

## Valores fictícios a substituir antes da carga

Regra (decidida em 09/12/2026): o passivo registra o **saldo devedor principal do extrato**, nunca a soma das parcelas.
Enquanto os dados reais não chegam, estes valores são fictícios (coerentes, mas inventados):

| Item | Valor fictício | Critério | Trocar por |
|---|---|---|---|
| 1.1.1.01 Banco do Brasil — Conta Corrente | R$ 1.500,00 | estimativa | saldo do extrato em 31/12/2026 |
| 1.1.2.01 Cartão Vale Alimentação | R$ 600,00 | estimativa | saldo do cartão VA em 31/12/2026 |
| 1.1.5.01 e 2.1.4.01 Recursos de terceiros (espelho) | R$ 1.000,00 | estimativa | extrato do fundo RF LP High em 31/12/2026 |
| DIV-05 Consignado BB Marisa (e 2.1.1.02) | R$ 8.520,35 | valor presente de 12 × 786,02 a 1,60% a.m. | saldo principal do extrato |

Com eles: Ativo R$ 395.200,93, Passivo R$ 333.727,57, PL R$ 61.473,36 (o teste `PacoteCargaRealTest` acompanha esses números).

O pacote real (v4, 22/12/2026) está em `pacote-carga-inicial-2027-real.json`, fora do Git. O `PacoteCargaRealTest`
também o importa quando o arquivo existe na máquina e confere o BP de abertura pelas somas do próprio arquivo.

## Decisões para a carga real (21/12/2026)

- **Despesas comuns continuam como COMUM.** Salários entram no banco pelo titular (RAFAEL, MARISA) e as despesas da casa
  saem como COMUM; a visão COMUM isolada pode mostrar ativo negativo ao longo do mês, mas o consolidado fecha, e é ele
  que vale.
- **Fatura do Cartão Magalu fora do inventário**, para bater com a aba 6 da planilha (POA v1.2). Com isso o orçamento
  importado da aba 6 deixa de avisar diferença nas parcelas de janeiro.
Saldos de BB e VA podem ser trocados depois pela tela de saldo inicial enquanto janeiro/2027 estiver aberto.

Conferir também no extrato os demais saldos e taxas (Manual 5.4, item 6.a.iii). Os empréstimos Fusesc têm correção pelo
INPC, que o sistema não modela: ajustar o saldo pelo extrato quando houver diferença.

## Ensaio geral

`carga/ensaio-geral.sh` zera o banco (`docker compose down -v`), importa este pacote, confere o BP de abertura nas quatro
visões, simula janeiro/2027 (folha pela transitória 1.1.3.01, parcelas em folha e em conta, despesas, teto variável) e
fecha e reabre o mês. Também confere o Razão de 1.1.1.01 e 1.1.3.01 e os selos do pacote de auditoria (balancete, BP, BO, BF, DFC) nas quatro visões. Com `PLANILHA=<planilha baixada em .xlsx>` importa também o orçamento da aba 6. Recusa rodar com o
banco já carregado, salvo com `CONFIRMAR_RESET=1`: **não usar depois da carga real**.

Para ensaiar sem apagar o banco de uso, suba um projeto Docker separado e rode com `PULAR_RESET=1` (o reset do script
apagaria o volume do projeto principal). Pare o projeto principal antes (`docker compose stop`), porque as portas são
as mesmas, e use um arquivo de override que só troca os `container_name` (ex.: `ensaio-db`, `ensaio-backend`,
`ensaio-frontend`):

    SCF_ENSAIO=true docker compose -p ensaio -f docker-compose.yml -f override.yml up -d --build
    PULAR_RESET=1 PLANILHA=painel.xlsx carga/ensaio-geral.sh
    docker compose -p ensaio -f docker-compose.yml -f override.yml down -v   # apaga só o volume do ensaio
    docker compose start

O fechamento só libera a partir do último dia do mês. O modo ensaio (`SCF_ENSAIO=true`) desliga essa trava para fechar
janeiro antes de 31/01/2027; o "Sobre o Sistema" e a pré-validação do fechamento avisam quando ele está ligado. O
banco de uso sobe sempre sem a variável.

## Backup

Cada fechamento mensal gera um backup (`pg_dump` em formato custom) em `backups/` na raiz do projeto, e a tela
Importação / Exportação tem o botão de backup rápido para antes de mexer em lote. A pasta fica fora do Git (dados reais).
Para restaurar um backup no banco do Docker (apaga o que está lá):

    docker exec -i financeiro_pai pg_restore -U postgres -d sistema_financeiro --clean --if-exists < backups/<arquivo>.dump

Ensaio de 21/12/2026: duas rodadas do zero com saída idêntica. Repetido depois de tirar a fatura Magalu: BP de
abertura com Passivo R$ 332.727,57 e PL R$ 61.473,36, sem aviso de parcelas no orçamento da aba 6 e todos os selos ok.
