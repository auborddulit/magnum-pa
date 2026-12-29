# Suivi

## Étapes
- [ ] 1. Les tâches : projet avec le kit, réglages Nextcloud, affichage des tâches
- [ ] 2. Les mails et les PDF : boîte mail, liens, contacts trouvés, import et
  partage de PDF, rangement dans `Assistant-IA/`
- [ ] 3. L'assistant : IA en mode test, questions et réponses, note de la tâche
- [ ] 4. L'autonomie : dépôt des brouillons, passage du lundi, notification,
  recherche sur le Web

## Décisions prises
- Nom : Magnum P.A. (P.A. pour *personal assistant*). Icône : une bulle de
  dialogue moustachue. La moustache est une caricature de moustache de flic :
  un chevron épais, aux pointes tombantes.
- App Android, dans un dépôt à part. Elle reprend le socle de John McClean,
  dont la version Android sera abandonnée au profit du Raspberry Pi.
- Point de départ : une liste dédiée dans Nextcloud Tâches. L'app ne lit
  qu'elle.
- Liens d'une tâche : contacts, noms de domaine et mots-clés, rattachés dans
  l'app. Un seul lien suffit, y compris des mots-clés seuls : l'app liste alors
  les contacts trouvés dans les mails, à rattacher d'un geste.
- Questions et réponses dans l'app, synchronisées dans la note de la tâche.
- PDF : pièces jointes des mails, import depuis l'app, partage Android
  (FairScan). Dossier Nextcloud : `Assistant-IA/`.
- Recherche de contacts sur le Web : oui, à la demande, tâche par tâche, pour
  des professionnels seulement. Appel séparé, qui ne voit ni mail ni PDF.
  Résultats « à vérifier », avec leur source.
- L'app n'envoie rien, ne supprime rien et démarre en mode test.
- Un passage par semaine, le lundi vers 12 h, plus le bouton « Faire le point ».
- Brouillons : jamais déposés d'office. L'utilisateur les lit dans l'app, puis
  touche « Déposer dans Brouillons ».
- Maquette de l'accueil : base validée, puis retravaillée pour des choix
  rapides (`maquettes/01-accueil.png`), avec l'écran d'une tâche
  (`02-tache.png`) et le partage d'un PDF (`03-partage.png`). Les trois sont
  validées.
- Après une réponse, l'app refait le point de la tâche tout de suite.
- Quatre étapes de codage au lieu de neuf, à la demande de l'utilisateur.
- Une décision, un geste : les questions arrivent avec des réponses à toucher,
  les brouillons avec « Lire » et « Déposer », depuis l'accueil.
- Vocabulaire : passage, point, « Faire le point », « À toi », « Déposer ».

## Questions en attente
- Modèle par défaut : Sonnet proposé pour la rédaction et les devis. À
  confirmer après les premiers essais (qualité et coût).
- Recherche sur le Web : faut-il pouvoir la relancer d'office à chaque
  passage pour certaines tâches, ou toujours à la main ?
- Métier, ton et signature de l'utilisateur : la réponse va dans l'app, jamais
  dans ce dépôt.
