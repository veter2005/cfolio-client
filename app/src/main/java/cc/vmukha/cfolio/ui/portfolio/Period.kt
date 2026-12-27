package cc.vmukha.cfolio.ui.portfolio

enum class Period(val label: String, val days: Int?) {
    D1("24ч", 1), W1("1Н", 7), M1("1М", 30), M3("3М", 90), M6("6М", 180), Y1("12М", 365), MAX("MAX", null);
}
