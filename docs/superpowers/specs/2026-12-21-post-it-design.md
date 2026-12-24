# Post-it (Galaxy S24 + Windows) : conception

Statut : approuvé (« Proposition 1 », liaison par Wi-Fi local).

## But
Avoir ses pense-bêtes toujours sous les yeux, sur le téléphone et sur le PC, sans ouvrir d'appli.
(Le but est notre lecture de la demande, pas une citation.)

## Objectifs
- Créer un post-it : texte, couleur du papier, forme (carré, arrondi, rond, cœur, étoile, bulle),
  police (une dizaine), taille et couleur de la police.
- S24 : liste, bouton « + », éditeur avec aperçu en direct, bouton « Épingler » qui pose un widget
  redimensionnable sur l'écran d'accueil. Un appui sur le widget ouvre l'éditeur.
- Windows : chaque post-it épinglé est une fenêtre flottante, déplaçable, redimensionnable,
  modifiable sur place, avec premier plan au choix. Retour au démarrage du PC.
- Liaison : QR code affiché par le PC, scanné une fois. Texte et style partagés ; position, taille
  et épinglage propres à chaque appareil. En cas de conflit, la version la plus récente l'emporte.
- Livraison : APK et installateur Windows, hors Play Store.

- Un post-it reste affiché jusqu'à ce que l'utilisateur le supprime lui-même (demandé le 21/12) :
  pas d'expiration, retour après redémarrage, Alt+F4 sans effet, suppression confirmée.

## Non-objectifs
Compte, service en ligne, synchronisation hors du réseau local, rappels, images, écran de verrouillage.

## À éviter absolument
- Des notes qui sortent du réseau local.
- Un post-it supprimé qui réapparaît, ou un texte perdu sans raison pendant une liaison.
- Un autre appareil du Wi-Fi capable de lire ou modifier les notes sans avoir scanné le QR code.

## Contraintes
- Un widget Android ne permet pas la saisie directe, et ses polices et formes doivent être dessinées en image.
- Android limite le travail en arrière-plan : liaison immédiate appli ouverte, périodique sinon.
- L'adresse du PC peut changer : il faut pouvoir le retrouver sans rescanner.

## Approches
1. **Wi-Fi local (choisie)** : ni compte ni Internet ; les deux appareils doivent être allumés sur le même réseau.
2. Service en ligne : à jour partout, mais compte requis et notes chez un tiers.
3. Sans liaison : le plus simple, mais double saisie.

## Laissé au constructeur
Langages, bibliothèques, protocole, liste exacte des polices (libres, identiques des deux côtés).

## Version 1.1 (validée le 22/12 : « ok pour toutes les options »)
- **Cases à cocher** : lignes commençant par « ☐ » ou « ☑ » dans le texte ; Entrée continue la liste, un appui coche.
- **Rappel** (`remind`, ms, 0 = aucun) : notification sur chaque appareil. Le post-it reste affiché.
- **Corbeille** (`trashed`) : supprimer y envoie. Jamais vidée automatiquement. Effacer définitivement = `deleted`.
- **Formes** : nuage, fleur, flèche, étiquette, hexagone. **Texte** : gras, souligné, barré, alignement.
- **Papier** : motif (lignes, carreaux, dégradé), punaise ou ruban, transparence du papier seul (30 à 100 %).
- **Photo** (remplit la forme) et **dessin** (par-dessus) : fichiers nommés par leur SHA-256, échangés à part des notes,
  réduits à 1000 px et sans données EXIF.
- **Dictée** : bouton sur le S24, hors ligne de préférence ; Windows + H sur le PC.
- **Catégorie** libre et **recherche** dans les deux listes.
- **Verrou** : ni modification ni suppression tant qu'il est actif.
- Bouton « 🎨 » à la place de « Aa ».
- Échange : la requête ajoute `have` (images possédées) et `blobs` ; la réponse ajoute `need` et `blobs`. Champs absents = version 1.0.

## 1.2 (S24) : places sur l'écran d'accueil

Constat sur un S24 : un widget épinglé restait invisible jusqu'à ce que l'écran d'accueil soit redessiné. Cause la plus probable, reproduite sur émulateur : l'image, cachée par la vue « place vide », n'était pas réaffichée au remplissage (corrigé). Les places évitent en plus d'épingler chaque post-it.

- Un widget sans post-it, ou dont le post-it est à la corbeille, est une place libre.
- Un nouveau post-it (créé sur le téléphone, reçu du PC ou restauré) prend la première place libre ; sinon il attend. Un post-it affiché n'est jamais remplacé.
- « Épingler » utilise d'abord une place libre, puis propose de réutiliser un doublon, puis passe par le lanceur. Un post-it déjà affiché est signalé.
