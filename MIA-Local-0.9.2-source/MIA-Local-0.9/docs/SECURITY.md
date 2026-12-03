# Segurança da MIA Local

- A aplicação executa a geração de respostas localmente no aparelho.
- O tráfego claro permanece desativado. Downloads de modelos e páginas de origem utilizam HTTPS.
- Modelos GGUF são tratados como dados não confiáveis, validados pelo cabeçalho e identificados por SHA-256.
- O hash identifica o arquivo, mas não comprova autoria, licença, procedência ou segurança do modelo.
- A inferência local depende de ARM64, memória disponível, compatibilidade do GGUF e recursos do aparelho.
- O modelo não recebe acesso direto à internet nem aos arquivos pessoais do aparelho por esta integração.
