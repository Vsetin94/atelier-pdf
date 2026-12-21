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
