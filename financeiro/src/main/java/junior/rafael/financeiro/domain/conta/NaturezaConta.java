package junior.rafael.financeiro.domain.conta;

public enum NaturezaConta {
    DEVEDORA,
    CREDORA;

    /** Classes 1 (Ativo) e 3 (VPD) são devedoras; 2 (Passivo e PL) e 4 (VPA) são credoras. */
    public static NaturezaConta daClasse(String codigo) {
        return switch (codigo.charAt(0)) {
            case '1', '3' -> DEVEDORA;
            case '2', '4' -> CREDORA;
            default -> throw new IllegalArgumentException("Classe de conta não suportada: " + codigo);
        };
    }
}
