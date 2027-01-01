package dev.szx.dimensionworks.cavefactory.logic;

public enum FactoryDimension {
    MAGNETIC("magnetic_caves", "磁场洞穴", "polarized_flux", "polarity_matrix", "polarity_residue", 0xFF9B6251),
    PRIMORDIAL("primordial_caves", "原始洞穴", "primordial_protoplasm", "genesis_matrix", "genesis_residue", 0xFF778A5B),
    TOXIC("toxic_caves", "毒化洞穴", "radionuclide_slurry", "decay_matrix", "decay_residue", 0xFF87904E),
    ABYSSAL("abyssal_chasm", "渊海陷窟", "abyssal_brine", "pressure_matrix", "pressure_residue", 0xFF588F92),
    FORLORN("forlorn_hollows", "异寂空谷", "umbral_condensate", "umbral_matrix", "umbral_residue", 0xFF76736A),
    CANDY("candy_cavity", "糖果龋洞", "supersaturated_syrup", "crystal_matrix", "crystal_residue", 0xFFA47A67);

    private final String path;
    private final String displayName;
    private final String fluidId;
    private final String matrixId;
    private final String residueId;
    private final int fluidColor;

    FactoryDimension(String path, String displayName, String fluidId, String matrixId, String residueId, int fluidColor) {
        this.path = path;
        this.displayName = displayName;
        this.fluidId = fluidId;
        this.matrixId = matrixId;
        this.residueId = residueId;
        this.fluidColor = fluidColor;
    }

    public String dimensionId() {
        return "alex_caves_dimensions:" + path;
    }

    public String path() {
        return path;
    }

    public String displayName() {
        return displayName;
    }

    public String fluidId() {
        return fluidId;
    }

    public String matrixId() {
        return matrixId;
    }

    public String residueId() {
        return residueId;
    }

    public int fluidColor() {
        return fluidColor;
    }
}
