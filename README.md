# ChessVisionAI

Aplicativo Android offline para:

- capturar o tabuleiro pela câmera;
- reconhecer ocupação e orientação das casas;
- sugerir a melhor jogada legal;
- corrigir manualmente o tabuleiro antes da análise.

## Como abrir

Abra a pasta `ChessVisionAI` no Android Studio ou execute:

```bash
./gradlew assembleDebug
```

O projeto usa Android SDK 35, Kotlin, CameraX e uma interface nativa em Kotlin.

## Uso

1. Autorize o uso da câmera.
2. Centralize todo o tabuleiro no quadrado da prévia.
3. Toque em **Escanear tabuleiro**.
4. Confirme ou ajuste as peças tocando em uma casa vazia/ocupada no editor.
5. Toque em **Melhor jogada**.

O motor de xadrez é executado integralmente no aparelho, sem API ou banco de dados externo.
