package junior.rafael.financeiro.importacao;

import java.util.List;

/** avisos: diferenças que não bloqueiam (ex.: parcelas da planilha × parcelas derivadas dos contratos). */
public record ImportacaoOrcamentoResultado(
        boolean simulacao,
        int itensCriados,
        int itensAlterados,
        int itensSemMudanca,
        List<String> avisos
) {
}
