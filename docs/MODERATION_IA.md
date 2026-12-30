# Modération IA des commentaires du Forum (AI-Powered Comment Moderation)

Chaque commentaire (création ou modification) est analysé automatiquement avant d'être enregistré.

```mermaid
flowchart LR
  C[Commentaire] --> N[NLP : normalisation<br/>leetspeak, lettres répétées/séparées,<br/>tokens, racines, n-grammes]
  N --> L[Lexique : insultes, vulgarité,<br/>agressivité, irrespect,<br/>harcèlement, discrimination]
  N --> M[Machine Learning :<br/>bayésien naïf entraîné<br/>au démarrage]
  C -.facultatif.-> G[IA générative<br/>Gemini / Claude / Ollama]
  L --> S[Score de toxicité 0-100<br/>+ niveau]
  M --> S
  G -.-> S
  S -->|score < 50| V[VISIBLE]
  S -->|score ≥ 50| F[FLAGGED<br/>avertissement à l'auteur<br/>notification aux admins]
  F -->|admin valide| A[APPROVED, visible]
  F -->|admin supprime| D[supprimé, auteur notifié]
```

## Analyse

| Étape | Rôle | Fichier |
|---|---|---|
| NLP | minuscules, accents, `c0nn4rd` → `connard`, `c.o.n.n.a.r.d` → `connard`, `connnnard` → `connard`, tokens latins et arabes, mots vides, racinisation, bigrammes, n-grammes de caractères 3-5 | `moderation/TextNormalizer.java` |
| Lexique | ~200 termes FR / darija / arabe / anglais, catégorie et gravité 1-4 ; mot entier (pas « con » dans « consultation ») ; bonus attaque directe (« t'es un… », « espèce de… ») et MAJUSCULES / « !!! » | `moderation/ToxicityLexicon.java` |
| Machine Learning | bayésien naïf multinomial binarisé, lissage de Laplace, entraîné sur `resources/moderation/toxicity-dataset.csv` (≈270 exemples fictifs étiquetés) ; validation croisée stratifiée à 5 plis au démarrage | `moderation/NaiveBayesToxicityModel.java` |
| IA générative (facultative) | même configuration que l'assistant de rédaction (`FORUM_AI_OPENAI_KEY`…) ; tient compte du contexte médical ; délai court (12 s) puis repli NLP + ML | `moderation/LlmToxicityClassifier.java` |
| Combinaison | sans IA générative : 0,55 × lexique + 0,45 × ML ; avec : 0,5 × IA + 0,25 × ML + 0,25 × lexique ; planchers : insulte forte/menace (lexique ≥ 75), ML ≥ 80 % | `moderation/ToxicityAnalyzer.java` |

Niveaux : **Aucune** (< 25), **Faible** (25-49), **Moyenne** (50-74), **Élevée** (≥ 75). Seuil de signalement : `forum.moderation.flag-threshold` (50).

Qualité mesurée du modèle ML (validation croisée 5 plis, jeu fourni) : exactitude ≈ 0,88, précision ≈ 0,89, rappel ≈ 0,85. Le jeu est petit et rédigé pour le projet : ces chiffres valident la chaîne, pas une performance de production. Pour l'améliorer, ajouter des lignes `0;texte` ou `1;texte` au CSV (le modèle est réentraîné à chaque démarrage).

## Comportement

- **Commentaire correct** : `VISIBLE`, publié tout de suite (notification de réponse à l'auteur de la discussion).
- **Commentaire inapproprié** : `FLAGGED`. La réponse contient `toxicityScore`, `toxicityLevel`, `toxicityCategories` et un `warning` affiché à l'auteur. Il reste visible pour son auteur et pour les administrateurs, masqué pour les autres membres. RabbitMQ `medilink.forum.comment.flagged.v1` → notification « Commentaire signalé par l'IA » aux administrateurs.
- **Administrateur** (`ADMIN` ou `MODERATOR`) : valide (→ `APPROVED`, visible, l'auteur est notifié) ou supprime (l'auteur est notifié avec le motif) — `medilink.forum.comment.moderated.v1`.
- Modifier un commentaire relance l'analyse.

## API (Gateway `http://localhost:9000`)

| Méthode | Chemin | Accès | Rôle |
|---|---|---|---|
| POST | `/api/forum/posts/{id}/comments` | 4 rôles | création + analyse automatique |
| PUT | `/api/forum/comments/{id}` | auteur | modification + nouvelle analyse |
| GET | `/api/forum/posts/{id}/comments` | 4 rôles | FLAGGED masqués sauf auteur et administrateurs |
| GET | `/api/forum/moderation/comments?status=FLAGGED\|APPROVED\|VISIBLE\|ALL` | ADMIN, MODERATOR | file, les plus toxiques d'abord (termes, explication, moteur) |
| PATCH | `/api/forum/moderation/comments/{id}/approve` | ADMIN, MODERATOR | valider |
| DELETE | `/api/forum/moderation/comments/{id}?reason=` | ADMIN, MODERATOR | supprimer |
| GET | `/api/forum/moderation/comments/stats` | ADMIN, MODERATOR | volumes, niveaux, catégories, qualité du modèle |
| POST | `/api/forum/moderation/toxicity/check` | ADMIN, MODERATOR | tester un texte `{"text": "..."}` (rien n'est enregistré) |

## Angular

Forum Santé : avertissement orange après un commentaire signalé, badge « Signalé par la modération IA » pour l'auteur ; pour ADMIN / MODERATOR, bouton **🛡️ Modération IA** (file avec score, niveau, catégories, termes et explication ; Valider / Supprimer ; statistiques du modèle ; outil « Tester le détecteur ») et badge de toxicité sur chaque commentaire.

## Tests

- `NlpAndLexiconTest` : normalisation, n-grammes, catégories, absence de faux positifs médicaux.
- `ToxicityAnalyzerTest` : validation croisée, textes corrects visibles, insultes ÉLEVÉE, leetspeak et insulte hors lexique (ML), IA générative simulée (serveur HTTP local).
- `CommentModerationIntegrationTest` : parcours complet avec la vraie sécurité Spring (FLAGGED, masquage, validation, suppression, 403, statistiques, modification).
- `docs/check-forum-moderation.py` : vérification de bout en bout sur la pile réelle (Keycloak, Gateway, RabbitMQ) après le lanceur.
