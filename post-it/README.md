# Post-it

Des post-it sur l'écran d'accueil du téléphone (Android 12 et plus) et sur le bureau Windows, reliés par le Wi-Fi de la maison. Ni compte, ni Internet.

Un post-it reste affiché jusqu'à ce que tu le supprimes.

## Installer

**Sur le PC** : lance `Post-it-Setup-1.1.0.exe`. Windows peut afficher « Windows a protégé votre ordinateur » (programme non signé) : « Informations complémentaires », puis « Exécuter quand même ». Post-it vit ensuite dans la zone de notification, près de l'horloge. Sans installation : extrais tout le ZIP dans un dossier, puis ouvre `Post-it.exe`.

**Sur le téléphone** : ouvre `Post-it-1.2.0-S24.apk` et accepte l'installation depuis cette source. Sur un Samsung, si l'installation est bloquée : Paramètres, Sécurité et confidentialité, Blocage automatique.

**Mettre à jour** : installe la nouvelle version par-dessus l'ancienne, sans rien désinstaller, et sur les deux appareils. Les post-it sont conservés.

**Relier les deux** : sur le PC, « Relier le téléphone » ; sur le téléphone, « Relier au PC », puis scanne le code. Si Windows demande d'autoriser Post-it sur le réseau, accepte.

## Utiliser

- **Téléphone** : crée un post-it, puis « Épingler ». Si tu ne le vois pas, regarde les autres pages de l'écran d'accueil : Android le pose là où il y a de la place. « + Place sur l'accueil » ajoute une place libre : les nouveaux post-it, du téléphone comme du PC, remplissent ces places tout seuls. Avec Home Up (Samsung), un élément ajouté peut rester caché jusqu'à ce que Home Up soit désactivé puis réactivé ; remplir une place déjà posée ne passe pas par là. Appui long sur le widget pour changer sa taille, simple appui pour l'ouvrir.
- **PC** : écris directement sur le post-it. La barre du dessous sert à le déplacer (⠿), en créer un autre (+), changer son style (🎨), le garder au premier plan (⇧), le supprimer (✕) et l'agrandir (◢).
- La position, la taille du post-it et l'épinglage sont propres à chaque appareil. Le texte et le style sont partagés.

## Options

- **Papier** : 11 formes, couleurs, motif (lignes, carreaux, dégradé), punaise ou ruban, opacité, photo, dessin.
- **Texte** : police, taille, couleur, gras, souligné, barré, alignement.
- **Cases à cocher** : bouton ☑, puis Entrée pour la ligne suivante. Un appui sur la case la coche.
- **Rappel** : le PC et le téléphone préviennent chacun de leur côté. Le post-it reste affiché. Le PC doit être allumé avec Post-it lancé ; sinon il prévient au retour, dans la limite de 24 h.
- **Catégorie et recherche** : dans la liste « Mes post-it ».
- **Verrou** : empêche de modifier ou de supprimer par erreur.
- **Corbeille** : un post-it supprimé y reste jusqu'à ce que tu le restaures ou l'effaces. Elle ne se vide jamais seule.
- **Dictée** : sur le téléphone, le bouton 🎤 utilise le service vocal d'Android, qui peut passer par Internet. Sur le PC, clique dans le post-it puis appuie sur Windows + H.

## Mise à jour entre les appareils

Le PC doit être allumé avec Post-it lancé, et le téléphone sur le même Wi-Fi.

- Appli ouverte sur le téléphone : quelques secondes.
- Appli fermée : environ toutes les 15 minutes, parfois plus si Android économise la batterie.
- Même post-it modifié des deux côtés : la version la plus récente est gardée.

« PC introuvable » : vérifie que Post-it est autorisé dans le pare-feu Windows (« Autoriser une application via le pare-feu », cases Privé et Public) et que le téléphone n'est pas sur un Wi-Fi invité.

## Développer

- `partage/` : formes, couleurs, polices et vecteurs de test communs. `pc/` : Electron. `android/` : Kotlin et Compose.
- PC : `npm install`, `npm test`, `npm start`, `npm run dist` (sous Windows).
- Android : `./gradlew testDebugUnitTest` (demande Node et `npm install` dans `pc/`), `./gradlew connectedDebugAndroidTest`, `./gradlew assembleRelease`.
- Signature : `android/keystore.properties` (hors dépôt) contient `storeFile`, `storePassword` et `keyAlias`. Il faut toujours la même clé pour que les mises à jour s'installent.
- Les polices sont libres ; licences dans `partage/polices/licences`.
