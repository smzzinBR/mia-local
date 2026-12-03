# MIA Local 0.9.2.2 — aplicativo Android em APK único

**Assistente de inteligência artificial com execução local no celular.**

A MIA Local carrega modelos GGUF compatíveis e executa a inferência no próprio aparelho. Toda a geração de respostas acontece no próprio aparelho.

## Compatibilidade
- Android 11 ou superior (`minSdk 30`).
- APK único, sem divisão por ABI.
- O runtime incluído nesta versão contém binário nativo `arm64-v8a`; a inferência local requer Android ARM64.
- Inferência via CPU. Aceleração GPU não está integrada.
- Desempenho depende de RAM livre, processador, tamanho do contexto, quantização e arquitetura do modelo.

## Recursos
- Capa oficial integrada como vinheta de abertura animada em fade/zoom.
- Superfícies translúcidas e detalhes azul-elétrico, preservando a identidade visual.
- Configurações com preferências salvas de tema/idioma, privacidade e créditos SM Web Solutions.
- Tema claro e tradução integral ainda não estão aplicados; a interface permanece em português e no visual escuro.
- Chat e histórico persistidos localmente.
- Catálogo de modelos GGUF com download pelo Android DownloadManager.
- Aviso antes do download, incluindo tamanho, procedência, licença e compatibilidade.
- Importação de `.gguf` ou `.zip` contendo exatamente um GGUF.
- Biblioteca privada, validação do cabeçalho GGUF e hash SHA-256.
- Carregamento e inferência local via llama.cpp.
- Ditado por voz usando o reconhecedor disponível no Android.
- Relatório local de crash.

## Privacidade e conexão
As mensagens e os pesos dos modelos não são enviados a servidores de IA. O acesso à internet é usado para baixar modelos e abrir suas páginas de origem. O ditado utiliza o reconhecedor de voz configurado no Android, que pode depender de um serviço do sistema.

## Recomendações para aparelhos com pouca memória
Comece com um modelo pequeno, preferencialmente entre 1B e 2B parâmetros, em quantização Q4 ou menor. Feche outros aplicativos antes de carregar o modelo. Modelos de 3B ou 4B podem não caber na memória disponível, mesmo quando o arquivo GGUF parece pequeno. A MIA faz uma verificação preventiva de RAM, mas isso não garante que todo modelo será carregado.

O runtime usa contexto de 1536 tokens e até quatro threads de CPU nesta configuração. A resposta é retornada de uma vez, sem streaming token a token.

## Compilar e instalar no Windows
1. Extraia o pacote completo.
2. Execute `INSTALAR_E_COMPILAR_MIA.bat`.
3. O script procura JDK 17/21, prepara Gradle 8.13 e Android SDK Platform 36 / Build Tools 36.0.0 / Platform-Tools.
4. O projeto executa `assembleDebug` e copia o APK para `%USERPROFILE%\Downloads\MIA-Local-0.9.2-debug.apk`.
5. Se encontrar exatamente um aparelho autorizado via ADB, tenta instalar/atualizar sem desinstalar a versão existente.

Requisitos: Windows 10/11, JDK 17 ou 21, internet na primeira compilação e espaço livre para SDK, Gradle e dependências.

## Limites conhecidos
- Inferência local ARM64 somente nesta distribuição.
- Sem aceleração GPU.
- Sem navegação na internet ou acesso direto a arquivos pessoais pelo modelo.
- Modelos de terceiros têm licenças e comportamentos próprios; confira a página de origem. O rótulo “uncensored” não garante ausência de salvaguardas.

## Validação
Execute `python scripts/validate_project.py` para verificações estruturais. Isso não substitui uma compilação Gradle real nem testes em aparelho físico.


ATUALIZACAO 0.9.2: ícone e capa do aplicativo atualizados com o emblema holográfico MIA fornecido pelo usuário.
