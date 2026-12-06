# Reviewed keep rules for Icon Lab (R8 full mode, resource shrinking on).
# The app uses no reflection, no serialization library and no WorkManager.
# Manifest components (MainActivity incl. the image share target, and the
# IconWidget receiver) are kept automatically by the aapt2 rules, but the widget
# provider is also named explicitly: a stripped or renamed provider would make
# the launcher pin sheet show the widget but never place it.
-keep class app.iconlab.IconWidget { *; }
# The launcher inflates the widget layout by resource id in its own process:
# resources referenced only from the provider xml / RemoteViews must survive shrinking.
-keep class app.iconlab.R$layout { *; }
-keep class app.iconlab.R$id { *; }
-keepattributes SourceFile,LineNumberTable
