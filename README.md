# S22 Gamepad (primeira versão de desenvolvimento)

Projeto Android para Samsung Galaxy S22 + Samsung DeX. A interface roda no telefone e tenta encaminhar os eventos para o Display 9 por meio de um Shizuku UserService.

## Compilar pelo GitHub (somente celular)
1. Crie um repositório novo no GitHub.
2. Envie todos os arquivos e pastas deste projeto para a raiz do repositório (não envie apenas o ZIP).
3. Abra a aba **Actions** e execute **Build APK** (ou faça um commit na branch `main`).
4. Quando terminar, abra a execução e baixe o artefato **S22-Gamepad-debug**.
5. Extraia o ZIP do artefato e instale `app-debug.apk`.

## Observações importantes
- Shizuku precisa estar iniciado e autorizado para o app.
- O Display 9 está fixo porque foi o identificador observado na configuração DeX deste aparelho. Se o DeX mudar o ID, será necessário alterar essa configuração.
- Esta é uma versão experimental. O envio de eventos de joystick/teclas precisa ser validado no GTA V; a compatibilidade do Android/Samsung DeX pode variar.
- O modo Editar Layout permite arrastar controles. Tocar em um controle no modo de edição aumenta seu tamanho em pequenos passos; use Padrão para restaurar.
- Os gatilhos são enviados como eixos LTRIGGER/RTRIGGER. O suporte do jogo precisa ser testado.
