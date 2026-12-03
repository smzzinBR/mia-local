# MIA Local — escopo do produto

A proposta desta versão é uma assistente de IA executada no próprio Android, usando modelos GGUF compatíveis.

## Recursos incluídos
- Chat com histórico local.
- Catálogo de modelos GGUF com download e aviso de procedência/licença.
- Importação de GGUF ou ZIP contendo um único GGUF.
- Biblioteca privada, verificação de integridade e carregamento do modelo local.
- Inferência via llama.cpp em dispositivos ARM64 compatíveis.
- Ditado de voz pelo reconhecedor disponível no Android.

## Limites técnicos conhecidos
- O runtime distribuído nesta versão inclui suporte nativo ARM64 (`arm64-v8a`).
- A inferência usa CPU; aceleração GPU não está integrada.
- A biblioteca atual retorna a resposta completa, sem streaming token a token.
- Compatibilidade, velocidade e qualidade variam conforme o modelo, quantização e aparelho.
