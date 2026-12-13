package sn.masae.gcm.api.reprise;

import org.apache.poi.ss.usermodel.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lecture des classeurs d'états antérieurs (fiches d'entrées et de sorties tenues sous Excel) :
 * détection des tableaux et de leurs colonnes, extraction des lignes, puis consolidation
 * des quantités restantes par article (entrées − sorties rapprochées).
 */
public final class RepriseLecteur {

    public enum Champ { DESIGNATION, QUANTITE, PRIX_UNITAIRE, MONTANT, DATE, NUMERO_BON, TIERS, REFERENCE, OBSERVATION, IDENTIFIANT }

    public enum Nature { ENTREES, SORTIES, IGNORER }

    /** Tableau à lire : feuille, ligne des titres (1 = première ligne), colonnes de la feuille (A = 0). */
    public record Tableau(String feuille, Nature nature, int ligneEntete, int premiereColonne, int derniereColonne,
                          Map<Champ, Integer> colonnes, String designationParDefaut) {
    }

    public record Colonne(int index, String lettre, String entete) {
    }

    public record TableauDetecte(Tableau tableau, String titre, List<Colonne> colonnes, int nbLignes, List<List<String>> apercu) {
    }

    public record LigneLue(String feuille, int ligne, Nature nature, String numeroBon, LocalDate date, String designation,
                           BigDecimal quantite, BigDecimal prixUnitaire, String tiers, String reference, String observation, String identifiant) {
    }

    public record Anomalie(String feuille, Integer ligne, String message) {
    }

    /** Article issu d'une ou plusieurs lignes d'entrée de même désignation, prix et identifiant. */
    public static final class Article {
        private final String cle;
        private final String designation;
        private final BigDecimal prixUnitaire;
        private final String identifiant;
        private BigDecimal quantiteEntree = BigDecimal.ZERO;
        private BigDecimal quantiteSortie = BigDecimal.ZERO;
        private LocalDate dateAcquisition;
        private final Set<String> origines = new LinkedHashSet<>();

        Article(String cle, String designation, BigDecimal prixUnitaire, String identifiant) {
            this.cle = cle;
            this.designation = designation;
            this.prixUnitaire = prixUnitaire;
            this.identifiant = identifiant;
        }

        public String cle() { return cle; }
        public String designation() { return designation; }
        public BigDecimal prixUnitaire() { return prixUnitaire; }
        public String identifiant() { return identifiant; }
        public BigDecimal quantiteEntree() { return quantiteEntree; }
        public BigDecimal quantiteSortie() { return quantiteSortie; }
        public BigDecimal reste() { return quantiteEntree.subtract(quantiteSortie); }
        public LocalDate dateAcquisition() { return dateAcquisition; }
        public String origine() { return String.join(" ; ", origines); }
    }

    public record Consolidation(List<Article> articles, List<Anomalie> anomalies, int lignesEntree, int lignesSortie) {
    }

    private static final DataFormatter FORMAT = new DataFormatter(Locale.FRANCE);
    private static final int LIGNES_EXPLOREES = 20;
    private static final int MAX_COLONNE = 16383;
    private static final Pattern DATE_TEXTE = Pattern.compile("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})");

    private RepriseLecteur() {
    }

    // ---- Détection ---------------------------------------------------------------------------

    /** Détecte les tableaux de chaque feuille : une ligne de titres, découpée en blocs séparés par une colonne vide. */
    public static List<TableauDetecte> analyser(Workbook wb) {
        List<TableauDetecte> res = new ArrayList<>();
        for (Sheet sh : wb) {
            List<TableauDetecte> repli = List.of();
            for (int r = sh.getFirstRowNum(); r <= Math.min(sh.getLastRowNum(), sh.getFirstRowNum() + LIGNES_EXPLOREES); r++) {
                Row row = sh.getRow(r);
                if (row == null) continue;
                List<int[]> blocs = blocs(row);
                List<TableauDetecte> trouves = new ArrayList<>();
                boolean complet = false;
                for (int[] b : blocs) {
                    Map<Champ, Integer> cols = detecterColonnes(row, b[0], b[1]);
                    boolean minimal = cols.containsKey(Champ.DESIGNATION) && cols.containsKey(Champ.QUANTITE);
                    boolean riche = cols.size() >= 3 && (cols.containsKey(Champ.QUANTITE) || cols.containsKey(Champ.MONTANT));
                    complet |= riche;
                    if (minimal || riche) {
                        String titre = titre(sh, r, b[0]);
                        Nature nature = nature(sh.getSheetName() + " " + titre);
                        Tableau t = new Tableau(sh.getSheetName(), nature, r + 1, b[0], b[1], cols,
                                cols.containsKey(Champ.DESIGNATION) ? null : titre);
                        trouves.add(detecte(sh, t, titre));
                    }
                }
                // Un tableau Désignation / Quantité seul peut être un récapitulatif placé au-dessus du tableau détaillé.
                if (complet) {
                    for (TableauDetecte d : repli) {
                        if (trouves.stream().noneMatch(x -> chevauche(x.tableau(), d.tableau()))) trouves.add(d);
                    }
                    repli = trouves;
                    break;
                }
                if (repli.isEmpty()) repli = trouves;
            }
            res.addAll(repli);
        }
        return res;
    }

    private static boolean chevauche(Tableau a, Tableau b) {
        return a.premiereColonne() <= b.derniereColonne() && b.premiereColonne() <= a.derniereColonne();
    }

    private static TableauDetecte detecte(Sheet sh, Tableau t, String titre) {
        Row entete = sh.getRow(t.ligneEntete() - 1);
        List<Colonne> colonnes = new ArrayList<>();
        for (int c = t.premiereColonne(); c <= t.derniereColonne(); c++) {
            colonnes.add(new Colonne(c, org.apache.poi.ss.util.CellReference.convertNumToColString(c), texte(entete.getCell(c))));
        }
        List<List<String>> apercu = new ArrayList<>();
        int n = 0;
        for (int r = t.ligneEntete(); r <= sh.getLastRowNum(); r++) {
            Row row = sh.getRow(r);
            if (row == null || vide(row, t.premiereColonne(), t.derniereColonne())) continue;
            n++;
            if (apercu.size() < 5) {
                List<String> l = new ArrayList<>();
                for (int c = t.premiereColonne(); c <= t.derniereColonne(); c++) l.add(texte(row.getCell(c)));
                apercu.add(l);
            }
        }
        return new TableauDetecte(t, titre, colonnes, n, apercu);
    }

    private static List<int[]> blocs(Row row) {
        List<int[]> blocs = new ArrayList<>();
        int debut = -1;
        for (int c = 0; c <= Math.max(row.getLastCellNum(), 0); c++) {
            boolean plein = !texte(row.getCell(c)).isBlank();
            if (plein && debut < 0) debut = c;
            if (!plein && debut >= 0) {
                blocs.add(new int[]{debut, c - 1});
                debut = -1;
            }
        }
        if (debut >= 0) blocs.add(new int[]{debut, row.getLastCellNum() - 1});
        return blocs;
    }

    private static String titre(Sheet sh, int ligneEntete, int colonne) {
        for (int r = sh.getFirstRowNum(); r < ligneEntete; r++) {
            Row row = sh.getRow(r);
            String t = row == null ? "" : texte(row.getCell(colonne));
            if (!t.isBlank()) return t.trim();
        }
        return null;
    }

    private static Nature nature(String libelle) {
        String n = normaliser(libelle);
        if (n.contains("sortie") || n.contains("repartition") || n.contains("affectation")) return Nature.SORTIES;
        return n.contains("entree") || n.contains("acquisition") ? Nature.ENTREES : Nature.IGNORER;
    }

    /** Ordre de résolution : les champs les plus spécifiques d'abord, une colonne ne servant qu'à un champ. */
    private static final List<Champ> ORDRE = List.of(Champ.NUMERO_BON, Champ.DATE, Champ.QUANTITE, Champ.PRIX_UNITAIRE, Champ.MONTANT,
            Champ.IDENTIFIANT, Champ.DESIGNATION, Champ.TIERS, Champ.OBSERVATION, Champ.REFERENCE);

    static Map<Champ, Integer> detecterColonnes(Row row, int debut, int fin) {
        Map<Champ, Integer> res = new EnumMap<>(Champ.class);
        Set<Integer> prises = new HashSet<>();
        for (Champ champ : ORDRE) {
            int meilleur = -1;
            int score = 0;
            for (int c = debut; c <= fin; c++) {
                if (prises.contains(c)) continue;
                int s = score(champ, normaliser(texte(row.getCell(c))));
                if (s > score) {
                    score = s;
                    meilleur = c;
                }
            }
            if (meilleur >= 0) {
                res.put(champ, meilleur);
                prises.add(meilleur);
            }
        }
        return res;
    }

    static int score(Champ champ, String h) {
        if (h.isBlank()) return 0;
        Set<String> mots = new HashSet<>(Arrays.asList(h.split(" ")));
        return switch (champ) {
            case NUMERO_BON -> mots.contains("bon") || mots.contains("bsd") || mots.contains("bordereau") && !h.contains("livr") ? 3 : 0;
            case DATE -> h.startsWith("date") ? 3 : h.contains("date") ? 2 : 0;
            case QUANTITE -> h.startsWith("quantit") || h.startsWith("quatit") || mots.contains("qte") || mots.contains("nombre") || mots.contains("nbre") ? 3 : 0;
            case PRIX_UNITAIRE -> mots.contains("pu") || h.contains("prix") ? 3 : 0;
            case MONTANT -> h.contains("valeur") || h.contains("montant") ? 3 : mots.contains("total") ? 1 : 0;
            case IDENTIFIANT -> h.contains("immatricul") || h.contains("serie") || h.contains("chassis") || h.contains("inventaire") ? 3 : 0;
            case DESIGNATION -> h.contains("designation") || h.contains("acquisition") || h.contains("materiel") || h.contains("article")
                    || h.contains("matiere") ? 3 : h.contains("marque") ? 2 : h.contains("libelle") && !h.contains("marche") ? 1 : 0;
            case TIERS -> h.contains("fournisseur") || h.contains("detenteur") || h.contains("beneficiaire") || h.contains("affectation")
                    || h.contains("destinataire") || mots.contains("lieu") || mots.contains("lieux") ? 3 : 0;
            case OBSERVATION -> h.contains("observation") || h.contains("remarque") ? 3 : h.contains("mouvement") ? 2 : 0;
            case REFERENCE -> mots.contains("ref") || h.contains("reference") ? 3 : h.contains("marche") || h.contains("contrat") || mots.contains("bl")
                    || h.contains("livr") ? 2 : 0;
        };
    }

    // ---- Extraction --------------------------------------------------------------------------

    /**
     * Lignes du tableau. Une ligne sans numéro de bon reprend le bon, la date, le tiers et la référence de la ligne précédente
     * (lignes de suite d'un même bon) ; les lignes de total et les lignes sans désignation ni quantité sont ignorées.
     */
    public static List<LigneLue> lire(Workbook wb, Tableau t, List<Anomalie> anomalies) {
        Sheet sh = t.feuille() == null ? null : wb.getSheet(t.feuille());
        if (t.premiereColonne() < 0 || t.derniereColonne() < t.premiereColonne() || t.derniereColonne() > MAX_COLONNE) {
            throw new IllegalArgumentException("Plage de colonnes invalide pour la feuille " + t.feuille());
        }
        if (sh == null) {
            anomalies.add(new Anomalie(t.feuille(), null, "Feuille introuvable dans le classeur"));
            return List.of();
        }
        List<LigneLue> res = new ArrayList<>();
        LigneLue precedente = null;
        Row entete = sh.getRow(t.ligneEntete() - 1);
        for (int r = t.ligneEntete(); r <= sh.getLastRowNum(); r++) {
            Row row = sh.getRow(r);
            if (row == null || vide(row, t.premiereColonne(), t.derniereColonne()) || ligneTotal(row, t) || repeteEntete(row, entete, t)) continue;
            int num = r + 1;
            String bon = chaine(row, t, Champ.NUMERO_BON);
            String designation = chaine(row, t, Champ.DESIGNATION);
            if (designation == null && t.designationParDefaut() != null && !t.designationParDefaut().isBlank()) {
                designation = t.designationParDefaut().trim();
            }
            BigDecimal quantite = nombre(row, t, Champ.QUANTITE);
            BigDecimal pu = nombre(row, t, Champ.PRIX_UNITAIRE);
            BigDecimal montant = nombre(row, t, Champ.MONTANT);
            if (designation == null && quantite == null) continue;
            if (designation == null) {
                anomalies.add(new Anomalie(t.feuille(), num, "Désignation absente : ligne ignorée"));
                continue;
            }
            if (quantite == null && montant != null && pu != null && pu.signum() > 0) {
                quantite = montant.divide(pu, 3, RoundingMode.HALF_UP).stripTrailingZeros();
            }
            if (quantite == null || quantite.signum() <= 0) {
                anomalies.add(new Anomalie(t.feuille(), num, "Quantité absente ou nulle pour « " + designation + " » : ligne ignorée"));
                continue;
            }
            if (pu == null && montant != null) pu = montant.divide(quantite, 2, RoundingMode.HALF_UP);
            if (pu != null && montant != null && pu.multiply(quantite).subtract(montant).abs().compareTo(BigDecimal.ONE) > 0) {
                anomalies.add(new Anomalie(t.feuille(), num, "« " + designation + " » : la valeur " + montant.toPlainString()
                        + " diffère de quantité × prix unitaire (" + pu.multiply(quantite).setScale(0, RoundingMode.HALF_UP).toPlainString()
                        + ") ; le prix unitaire est retenu"));
            }
            boolean suite = bon == null && precedente != null;
            LocalDate date = date(row, t);
            String tiers = chaine(row, t, Champ.TIERS);
            String reference = chaine(row, t, Champ.REFERENCE);
            if (suite) {
                bon = precedente.numeroBon();
                if (date == null) date = precedente.date();
                if (tiers == null) tiers = precedente.tiers();
                if (reference == null) reference = precedente.reference();
            }
            LigneLue l = new LigneLue(t.feuille(), num, t.nature(), bon, date, designation, quantite, pu, tiers, reference,
                    chaine(row, t, Champ.OBSERVATION), chaine(row, t, Champ.IDENTIFIANT));
            res.add(l);
            precedente = l;
        }
        return res;
    }

    private static boolean repeteEntete(Row row, Row entete, Tableau t) {
        if (entete == null || t.colonnes() == null) return false;
        Integer c = t.colonnes().getOrDefault(Champ.DESIGNATION, t.colonnes().get(Champ.QUANTITE));
        if (c == null) return false;
        String v = normaliser(texte(row.getCell(c)));
        return !v.isEmpty() && v.equals(normaliser(texte(entete.getCell(c))));
    }

    private static final Pattern TOTAL = Pattern.compile("(sous )?(total|totaux)( general| generale)?( (du|de|des|de la|par|pour|au|aux) ([a-z].*|[0-9]{4}( .*)?)| entrees| sorties| acquisitions)?( [0-9 ]*)?");

    /** Ligne de total (« TOTAL », « Total général 2022 », « Total du mois »…), sans confondre un article dont le nom commence par « Total ». */
    private static boolean ligneTotal(Row row, Tableau t) {
        for (int c = t.premiereColonne(); c <= Math.min(t.premiereColonne() + 1, t.derniereColonne()); c++) {
            if (TOTAL.matcher(normaliser(texte(row.getCell(c)))).matches()) return true;
        }
        String d = chaine(row, t, Champ.DESIGNATION);
        return d != null && TOTAL.matcher(normaliser(d)).matches();
    }

    private static boolean vide(Row row, int debut, int fin) {
        for (int c = Math.max(debut, 0); c <= Math.min(fin, row.getLastCellNum()); c++) {
            if (!texte(row.getCell(c)).isBlank()) return false;
        }
        return true;
    }

    private static Cell cellule(Row row, Tableau t, Champ champ) {
        Integer c = t.colonnes() == null ? null : t.colonnes().get(champ);
        return c == null ? null : row.getCell(c);
    }

    private static String chaine(Row row, Tableau t, Champ champ) {
        String s = texte(cellule(row, t, champ)).replaceAll("\\s+", " ").trim();
        return s.isEmpty() ? null : s;
    }

    private static BigDecimal nombre(Row row, Tableau t, Champ champ) {
        Cell c = cellule(row, t, champ);
        if (c == null) return null;
        CellType type = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (type == CellType.NUMERIC) return BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros();
        String s = texte(c).replaceAll("[\\s\\u00a0\\u202f]", "").replace("FCFA", "").replace("F", "").replace(',', '.');
        try {
            return s.isEmpty() ? null : new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDate date(Row row, Tableau t) {
        Cell c = cellule(row, t, Champ.DATE);
        if (c == null) return null;
        CellType type = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        Matcher m = DATE_TEXTE.matcher(texte(c));
        if (!m.find()) return null;
        int an = Integer.parseInt(m.group(3));
        try {
            return LocalDate.of(an < 100 ? 2000 + an : an, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    /** Valeur affichée ; pour une formule, le dernier résultat enregistré par Excel (le classeur n'est pas recalculé). */
    private static String texte(Cell c) {
        if (c == null) return "";
        try {
            if (c.getCellType() == CellType.FORMULA) {
                return switch (c.getCachedFormulaResultType()) {
                    case NUMERIC -> FORMAT.formatRawCellContents(c.getNumericCellValue(), c.getCellStyle().getDataFormat(),
                            c.getCellStyle().getDataFormatString());
                    case STRING -> c.getStringCellValue();
                    case BOOLEAN -> String.valueOf(c.getBooleanCellValue());
                    default -> "";
                };
            }
            return FORMAT.formatCellValue(c);
        } catch (RuntimeException e) {
            return c.toString();
        }
    }

    // ---- Consolidation -----------------------------------------------------------------------

    private static final DateTimeFormatter JJMMAAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Regroupe les entrées en articles (désignation, prix unitaire, identifiant) puis impute chaque sortie sur l'article
     * le plus proche ayant encore un reste : désignation la plus voisine, puis même prix unitaire ; à défaut de mot commun,
     * un article de même prix unitaire, signalé pour vérification. Les quantités non imputables sont signalées.
     */
    public static Consolidation consolider(List<LigneLue> lignes) {
        Map<String, Article> articles = new LinkedHashMap<>();
        List<Anomalie> anomalies = new ArrayList<>();
        int nE = 0;
        int nS = 0;
        for (LigneLue l : lignes) {
            if (l.nature() != Nature.ENTREES) continue;
            if (l.prixUnitaire() == null) {
                anomalies.add(new Anomalie(l.feuille(), l.ligne(), "Prix unitaire absent pour l'entrée « " + l.designation() + " » : ligne ignorée"));
                continue;
            }
            nE++;
            BigDecimal pu = l.prixUnitaire().setScale(2, RoundingMode.HALF_UP);
            String cle = normaliser(l.designation()) + "|" + pu.toPlainString() + "|" + (l.identifiant() == null ? "" : normaliser(l.identifiant()));
            Article a = articles.computeIfAbsent(cle, k -> new Article(k, l.designation(), pu, l.identifiant()));
            a.quantiteEntree = a.quantiteEntree.add(l.quantite());
            if (l.date() != null && (a.dateAcquisition == null || l.date().isBefore(a.dateAcquisition))) a.dateAcquisition = l.date();
            a.origines.add(origine(l));
        }
        Map<String, List<LigneLue>> parPrix = new LinkedHashMap<>();
        for (LigneLue l : lignes) {
            if (l.nature() != Nature.SORTIES) continue;
            nS++;
            BigDecimal reste = l.quantite();
            while (reste.signum() > 0) {
                Article a = rapprocher(l, articles.values());
                if (a == null) a = rapprocherParPrix(l, articles.values());
                if (a == null) break;
                if (communs(mots(l.designation()), mots(a.designation())) == 0) {
                    parPrix.computeIfAbsent(l.designation() + " » de l'entrée « " + a.designation(), k -> new ArrayList<>()).add(l);
                }
                BigDecimal q = reste.min(a.reste());
                a.quantiteSortie = a.quantiteSortie.add(q);
                reste = reste.subtract(q);
            }
            if (reste.signum() > 0) {
                anomalies.add(new Anomalie(l.feuille(), l.ligne(), "Sortie de " + reste.stripTrailingZeros().toPlainString() + " « " + l.designation()
                        + " »" + (l.numeroBon() == null ? "" : " (bon " + l.numeroBon() + ")") + " sans entrée correspondante disponible : non déduite"));
            }
        }
        parPrix.forEach((libelle, ls) -> anomalies.add(new Anomalie(ls.get(0).feuille(), ls.get(0).ligne(), "Sortie « " + libelle
                + " » rapprochée par le seul prix unitaire" + (ls.size() > 1 ? " (" + ls.size() + " lignes à partir de celle-ci)" : "") + " : à vérifier")));
        return new Consolidation(new ArrayList<>(articles.values()), anomalies, nE, nS);
    }

    private static Article rapprocher(LigneLue s, Collection<Article> articles) {
        Set<String> mots = mots(s.designation());
        Article meilleur = null;
        int meilleurScore = 0;
        for (Article a : articles) {
            if (a.reste().signum() <= 0) continue;
            int score = communs(mots, mots(a.designation())) * 10;
            String id = normaliser(s.identifiant());
            if (!id.isEmpty() && id.equals(normaliser(a.identifiant()))) score += 100;
            if (score == 0) continue;
            if (s.prixUnitaire() != null && s.prixUnitaire().compareTo(a.prixUnitaire()) == 0) score += 5;
            if (score > meilleurScore) {
                meilleurScore = score;
                meilleur = a;
            }
        }
        return meilleur;
    }

    private static Article rapprocherParPrix(LigneLue s, Collection<Article> articles) {
        if (s.prixUnitaire() == null) return null;
        return articles.stream().filter(a -> a.reste().signum() > 0 && a.prixUnitaire().compareTo(s.prixUnitaire()) == 0).findFirst().orElse(null);
    }

    private static int communs(Set<String> a, Set<String> b) {
        int n = 0;
        for (String x : a) {
            for (String y : b) {
                if (x.equals(y) || x.length() >= 4 && y.length() >= 4 && (x.startsWith(y) || y.startsWith(x))) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    private static final Set<String> MOTS_VIDES = Set.of("de", "du", "des", "la", "le", "les", "et", "en", "pour", "avec", "a", "au", "aux", "d", "l", "un", "une");

    static Set<String> mots(String s) {
        Set<String> res = new LinkedHashSet<>();
        for (String m : normaliser(s).split(" ")) {
            if (m.length() > 1 && !MOTS_VIDES.contains(m)) res.add(m.endsWith("s") && m.length() > 3 ? m.substring(0, m.length() - 1) : m);
        }
        return res;
    }

    private static String origine(LigneLue l) {
        StringBuilder sb = new StringBuilder(l.numeroBon() == null ? "Ligne " + l.ligne() : "BE " + l.numeroBon());
        if (l.date() != null) sb.append(" du ").append(JJMMAAAA.format(l.date()));
        if (l.tiers() != null) sb.append(" — ").append(l.tiers());
        return sb.toString();
    }

    /** Minuscules sans accents ni ponctuation, espaces simples. */
    public static String normaliser(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return n.replaceAll("[^a-z0-9]+", " ").trim();
    }

    // ---- Nomenclature ------------------------------------------------------------------------

    /** Mots caractéristiques des comptes usuels, rattachés à un mot du libellé du compte. */
    private static final Map<String, List<String>> EVOCATEURS = Map.of(
            "informatique", List.of("ordinateur", "portable", "imprimante", "photocopieur", "photocopieuse", "scanner", "scanneur", "onduleur",
                    "serveur", "projecteur", "videoprojecteur", "ecran", "clavier", "souris", "multifonction", "laptop", "tablette"),
            "mobilier", List.of("bureau", "chaise", "fauteuil", "armoire", "table", "etagere", "classeur", "caisson", "banc", "canape"),
            "roulant", List.of("vehicule", "moto", "motocyclette", "voiture", "camion", "pick", "l200", "prado", "tracteur", "remorque",
                    "suzuki", "toyota", "mitsubishi"),
            "logiciel", List.of("logiciel", "licence", "antivirus"),
            "fourniture", List.of("papier", "rame", "stylo", "enveloppe", "agrafeuse", "chemise"),
            "carburant", List.of("gasoil", "essence", "lubrifiant"),
            "consommable", List.of("toner", "cartouche", "encre", "ruban"));

    public record CompteCandidat(Long id, String libelle) {
    }

    /** Compte dont le libellé (ou ses mots évocateurs) partage le plus de mots avec la désignation ; {@code null} si aucun. */
    public static Long proposerCompte(String designation, List<CompteCandidat> comptes) {
        Set<String> mots = mots(designation);
        Long meilleur = null;
        int meilleurScore = 0;
        for (CompteCandidat c : comptes) {
            Set<String> vocabulaire = new LinkedHashSet<>(mots(c.libelle()));
            for (String m : mots(c.libelle())) {
                EVOCATEURS.forEach((cle, liste) -> {
                    if (m.startsWith(cle)) liste.forEach(x -> vocabulaire.add(x));
                });
            }
            int score = communs(mots, vocabulaire);
            if (score > meilleurScore) {
                meilleurScore = score;
                meilleur = c.id();
            }
        }
        return meilleur;
    }
}
