Champ de formulaire avec libellé, aide et message d'erreur.

- Toujours un libellé visible (`pm-field__label`) au-dessus du champ ; le texte indicatif ne remplace jamais le libellé.
- Aide en `pm-field__hint` (`ink-muted`), erreur en `pm-field__error` (`danger`) avec une icône et une phrase qui dit quoi faire.
- Montants : `pm-input-group` avec le suffixe « FCFA » ; chiffres séparés par des espaces (25 000).
- Téléphone : format sénégalais (77 123 45 67), indicatif +221 ajouté par le système.
- Hauteur 48 px (`control-height`), bordure `line-strong`, focus `focus`.
