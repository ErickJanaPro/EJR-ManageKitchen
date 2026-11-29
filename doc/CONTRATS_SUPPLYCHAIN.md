# Contrats du domaine `supplychain` (Dev 1 — Rayane)

Ce que le domaine **Supply Chain** fournit aux deux autres domaines. Toute modification d'un contrat est annoncée à l'équipe **avant** d'être fusionnée.

## 1. Pour Erick (operations) : ports implémentés

`SupplyChainAdapter` (`supplychain/recipe/`) implémente `MenuCatalogPort` et `StockPort`. Il est actif quand `app.stubs.supplychain=false` (valeur par défaut depuis F3) et remplace `StubSupplyChainAdapter`.

- `findDish(id)` renvoie le plat même s'il est indisponible ; `available` vaut `true` si le plat est actif **et** si le stock couvre au moins une portion.
- `consumeIngredientsFor(lines)` déduit, pour chaque ingrédient, `quantité de la fiche technique × portions`. Les lignes d'un même plat sont regroupées. Stock insuffisant : `InsufficientStockException` (HTTP 409) avec le nom de l'ingrédient.
- La méthode rejoint la transaction de la commande (jamais `REQUIRES_NEW`) : si un ingrédient manque, **rien** n'est décrémenté.
- **Tests** : `application-test.yml` garde `app.stubs.supplychain: true`, car les tests du domaine operations et customer commandent les plats 1 à 4 du simulateur.

## 2. Pour Joël (customer) : menu réel

À injecter dans ton service à la place de `CustomerMenuMockService` :

```java
@Autowired DishService dishService;
List<DishResponse> menu = dishService.availableMenu();   // plats actifs avec stock suffisant
```

`DishResponse` : `id, name, description, price, imageUrl, category, active, available, cost, allergens, diets, lines, createdAt`.

- **Allergènes** : `allergens` utilise les **mêmes noms** que `customer.profile.Allergen` (`GLUTEN`, `LACTOSE`, `FRUITS_A_COQUE`, `ARACHIDES`, `OEUFS`, `SOJA`, `CRUSTACES`, `POISSON`). Pour exclure un plat : `dish.allergens()` contient `profile.allergens().name()`.
- **Régimes** : `diets` liste les régimes **compatibles** (`VEGETARIEN`, `VEGAN`, `PESCETARIEN`, `SANS_PORC`). Un client `AUCUN` accepte tout. Un client `VEGETARIEN` ne garde que les plats dont `diets` contient `VEGETARIEN`.
- Pas de dépendance de code entre les deux domaines : le rapprochement se fait par le nom des constantes.
- `GET /api/customer/menu` (public) reste ta route : c'est à toi de l'alimenter avec `availableMenu()`.

## 3. API back-office (ADMIN, lecture CUISINIER)

| Méthode | Route | Rôle |
|---|---|---|
| GET | `/api/dishes`, `/api/dishes/menu`, `/api/dishes/{id}` | ADMIN, CUISINIER |
| POST / PUT / DELETE | `/api/dishes[/{id}]` | ADMIN |
| GET / POST / PUT | `/api/stock/...` | voir F2 |

## 4. Pour F4 Finances

`DishResponse.cost` : coût matière d'une portion (somme `quantité × prix unitaire`). Le chiffre d'affaires vient de `OrderQueryService.revenueBetween(...)`.

## 5. Finances (F4) : API ADMIN

| Méthode | Route | Contenu |
|---|---|---|
| GET | `/api/finance/summary?from=AAAA-MM-JJ&to=AAAA-MM-JJ` | Synthèse d'une période (défaut : du 1er du mois à aujourd'hui) |
| GET | `/api/finance/dishes` | Coût, marge et taux de marge d'une portion pour chaque plat actif |

- Chiffre d'affaires : `OrderQueryService.revenueBetween(...)` (commandes `LIVREE` / `RECUPEREE`).
- Achats, matière consommée et pertes d'inventaire : mouvements de stock valorisés au **prix de l'ingrédient figé au moment du mouvement** (colonne `stock_movement.unit_price`).
- La matière est comptée à la commande et le chiffre d'affaires à la remise : de petits écarts sont normaux sur une courte période.

## 6. Back-office d'administration (`/admin/`)

Interface web réservée aux comptes **ADMIN** (HTML/CSS/JS sans dépendance, dans `static/admin/`). Elle se connecte avec `POST /api/auth/login` et envoie le jeton JWT à chaque appel.

| Écran | Contenu | API utilisées |
|---|---|---|
| Tableau de bord | CA, matière consommée, marges, pertes, achats, valeur du stock sur une période ; rentabilité des plats ; alertes de stock ; commandes en cours | `/api/finance/*`, `/api/stock/low`, `/api/orders` |
| Commandes | Liste filtrable, détail avec **ingrédients décrémentés du stock**, changement de statut | `/api/orders`, `/api/orders/{id}/status`, `/api/dishes` |
| Stock | Niveaux, réception, inventaire, seuils, historique par ingrédient et **journal global** (dont les sorties dues aux commandes) | `/api/stock/*` dont `GET /api/stock/movements` |
| Plats & recettes | CRUD des plats, fiche technique, allergènes, régimes, disponibilité | `/api/dishes` |
| Fournisseurs | CRUD des fournisseurs, ajout d'ingrédients | `/api/suppliers` |

- **Sécurité** : seuls les fichiers statiques de `/admin/**` sont publics (`SecurityConfig`, revue des trois membres requise). Toutes les API restent protégées par JWT et par rôle ; un compte non administrateur est refusé dès la connexion.
- **Affichage** : toutes les données sont insérées dans la page par `textContent` (jamais `innerHTML`), donc un nom de plat ou d'ingrédient ne peut pas injecter de HTML.
- **Accès** : `http://localhost:8080/admin/` (ou `/admin/index.html`).
