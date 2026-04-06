# 🎙️ Assistente de Voz Android (Hybrid Voice Assistant + Multi-LLM + Minerva Voting)

Este repositório contém um protótipo funcional de **Assistente Virtual de Voz para Android**, implementado em **Kotlin**, com pipeline completo de:

- Captura de áudio (PCM)
- Detecção de silêncio (RMS)
- Construção manual de WAV
- Speech-to-Text via **Whisper (Hugging Face Router)**
- Classificação determinística de intenção (**IntentMatcher + Scoring**)
- Execução offline de intents críticas (ex.: hora)
- Delegação para múltiplos modelos de linguagem (**Multi-LLM Orchestrator**)
- Votação por maioria + desempate com **Voto de Minerva**
- Validação e sanitização de saída (guardrails)
- Text-to-Speech (Android TTS pt-BR)
- Persistência completa de logs semânticos (Room DB)
- Auditoria detalhada das respostas de cada LLM
- Relatórios e métricas de impacto (Minerva + segurança)

---

# 📌 Objetivo do Projeto

O objetivo é construir um assistente híbrido **mais previsível e auditável** do que assistentes puramente neurais.

A arquitetura evita que intents críticas sejam respondidas diretamente por LLMs e permite medir:

- taxa de uso de LLM
- impacto do Minerva na qualidade (Minerva Impact)
- segurança em intents críticas (CSR)
- métricas por intent e confiança
- avaliação humana (OK/NOK)
- comparação entre respostas de modelos diferentes
- auditoria do voto final (maioria ou Minerva)

---

# 🧱 Arquitetura Geral (Visão Macro)

Pipeline principal:

1. 🎤 Captura de áudio (AudioRecord PCM 16kHz)
2. 🔇 Detecção de silêncio via RMS
3. 📦 Construção de WAV manualmente
4. 🧠 Speech-to-Text (Whisper HF Router)
5. 🔍 IntentMatcher determinístico (score + regras fortes)
6. 📌 Decisão:
   - DIRECT_ACTION → execução local
   - DELEGATE_TO_LLM → consulta multi-LLM
   - ASK_USER_REPEAT → pede repetição
7. 🤖 Orquestração multi-LLM
8. 🗳️ Votação (maioria / Minerva tie-break)
9. 🛡️ OutputValidator (guardrails)
10. 🔊 TTS (pt-BR)
11. 🧾 Log completo no banco (Room)
12. 📊 Relatório de métricas (Minerva Impact / CSR / pipeline summary)

---

# 📂 Estrutura de Pacotes

## `ui/`

Contém a UI principal e o pipeline end-to-end.

- `MainActivity.kt`
  - grava áudio
  - detecta silêncio
  - envia para Whisper
  - executa IntentMatcher
  - decide Action/LLM
  - salva logs e auditoria
  - dispara TTS

---

## `voice/`

Gerencia Text-to-Speech.

- `TtsManager.kt`
  - inicializa TTS
  - configura pt-BR
  - speak() / shutdown()

---

## `intent/`

Camada determinística para reconhecimento de intenção.

- `IntentDefinition.kt` → define intents
- `IntentCatalog.kt` → catálogo de intents suportadas
- `DeterministicScorer.kt` → calcula score keyword/pattern
- `IntentMatcher.kt` → normaliza texto e decide intent + confidence + Decision
- `IntentResult.kt` → retorno padronizado

`Decision` enum:

- DIRECT_ACTION
- DELEGATE_TO_LLM
- ASK_USER_REPEAT

---

## `actions/`

Executa ações offline determinísticas.

- `ActionHandler.kt`
  - exemplo atual: GET_TIME

---

## `response/`

Camada de resposta final (determinística + validação de saída).

- `AssistantResponse.kt` → modelo de resposta
- `ResponseCatalog.kt` → templates determinísticos (ex.: hora)
- `ResponseResolver.kt` → resolve intent → resposta
- `OutputValidator.kt`
  - sanitiza resposta LLM
  - corta texto longo
  - bloqueia respostas fracas/meta
  - evita respostas incoerentes com intent esperada

---

## `llm/`

Clientes de LLM.

- `LlmClient.kt` → interface padrão
- `HuggingFaceRouterLlmClient.kt`
  - chama `https://router.huggingface.co/v1/chat/completions`
  - suporta múltiplos modelos
  - logs detalhados em DEBUG
- `MockLlmClient.kt`
  - simula respostas para testes offline

---

## `orchestration/`

Orquestração multi-LLM e votação.

- `LlmOrchestrator.kt`
  - chama múltiplos modelos em paralelo
  - timeout por modelo
  - aplica circuit breaker
  - votação por maioria
  - desempate via MinervaVoter
- `Candidate.kt` → resposta candidata por modelo
- `VoteAggregator.kt` → voto por consenso textual (canonical form)
- `MinervaVoter.kt` → heurística de qualidade para desempate
- `VoteDecision.kt` → resultado final da votação
- `LlmCircuitBreaker.kt`
  - bloqueia modelo após N falhas consecutivas

---

## `data/`

Persistência completa via Room.

### `data/db/`

- `SemanticEntity.kt` → tabela `semantic_log`
- `SemanticDao.kt` → queries + updates
- `SemanticDatabase.kt`
  - version incrementado conforme schema
  - migrações robustas
  - fallbackToDestructiveMigration habilitado (modo protótipo)
- `IntentMetrics.kt`
  - DTOs para queries agregadas

### `data/repository/`

- `SemanticLogRepository.kt`
  - salva log inicial
  - atualiza resultado LLM + auditoria completa
  - registra trueIntent
  - registra avaliação OK/NOK
  - retorna métricas agregadas

---

## `metrics/`

Geração de relatório consolidado.

- `SemanticMetricsService.kt`
  - Minerva Impact
  - CSR (Critical Safety Rate)
  - LLM Usage Breakdown
  - Pipeline Summary

---

## `semantic/preprocessing/`

Preparação do request semântico.

- `SemanticRequest.kt`
- `SemanticPreProcessor.kt`

---

# 🗄️ Banco de Dados (Room)

A tabela principal é:

## `semantic_log`

Cada interação do usuário gera um registro completo com auditoria do pipeline.

### Campos principais

- `originalText`
- `normalizedText`
- `predictedIntent`
- `confidence`
- `trueIntent` (preenchido depois)
- `decision`
- `usedLlm`
- `usedMinerva`
- `finalModel`
- `finalAnswer`
- `responseOk` (OK/NOK/null)
- `timestamp`

---

# 📌 Auditoria Multi-LLM (Novo)

Quando o fluxo passa por LLM, o banco registra também:

- `voteMode`
  - `MAJORITY` → decisão por maioria
  - `MINERVA` → decisão via desempate Minerva

### `llmCandidatesJson`

JSON completo com todas as respostas recebidas:

```json
[
  {"model":"Meta-Lhama","text":"..."},
  {"model":"Qwen","text":"..."},
  {"model":"Deepseek","text":"..."}
]
```

Além disso, para facilitar inspeção em colunas no **Database Inspector**, foram adicionadas colunas dedicadas para cada modelo:

- `llmMetaText`
- `llmQwenText`
- `llmDeepseekText`

Isso permite visualizar claramente:

- o que cada modelo respondeu individualmente
- qual foi a resposta final entregue ao usuário
- qual método escolheu a resposta (**Minerva** ou **Maioria**)

---

# 🧠 Intent Determinístico (Como funciona)

O `IntentMatcher` executa:

- normalização do texto (remove acentos/pontuação)
- regras fortes (ex.: `GET_TIME`)
- scoring por catálogo (`keywords + patterns`)
- decisão baseada em thresholds

Regras:

- `score >= 0.75` → `DIRECT_ACTION`
- `0.60 <= score < 0.75` → `DELEGATE_TO_LLM`
- `UNKNOWN` → `DELEGATE_TO_LLM`
- input curto/vazio → `ASK_USER_REPEAT`

---

# 🤖 Multi-LLM Orchestration

A orquestração consulta múltiplos modelos em paralelo:

- Meta-Llama 3.1 8B
- Qwen 2.5 7B
- DeepSeek V3.2

Estratégia:

1. coleta candidatos válidos
2. aplica votação por maioria (`VoteAggregator`)
3. se houver empate → desempate via `MinervaVoter`
4. retorna `VoteDecision` contendo:
   - texto final
   - modelo vencedor
   - flag `usedMinerva`
   - lista de candidatos

---

# 🗳️ Voto de Minerva (Tie-break)

O `MinervaVoter` aplica heurísticas para escolher a melhor resposta:

- penaliza respostas fracas (`"não entendi"`, `"pode repetir"`)
- penaliza respostas meta (`"sou uma IA"`, `"não posso"`)
- bônus para formatos esperados (ex.: hora em `HH:mm`)
- leve preferência por respostas curtas (TTS-friendly)

---

# 🛡️ OutputValidator (Guardrails)

Toda resposta LLM passa por validação antes de ser exibida/falada:

- bloqueia respostas fracas ou meta
- limita tamanho máximo (`300 chars`)
- evita respostas incoerentes com intent esperada
- fallback seguro se necessário

---

# 🔊 TTS (Text-to-Speech)

O `TtsManager` usa o Android `TextToSpeech`:

- idioma fixo: `pt-BR`
- `QUEUE_FLUSH` para interromper fala anterior
- shutdown seguro no `onDestroy`

---

# 🎛️ Funcionalidades Escondidas (Validação e Métricas)

O protótipo possui modos de validação para facilitar dataset e auditoria.

---

## Avaliar resposta LLM (OK / NOK)

📌 Long press no texto reconhecido (`tvRecognizedText`)

Ciclo:

- `null → OK → NOK → null`

Persistido no banco como `responseOk`.

---

## Mostrar relatório de métricas

📌 Clique no status (`tvStatus`):

- Duplo clique → exibe relatório
- Triplo clique → volta para tela normal

O relatório inclui:

- Minerva Impact (delta com/sem Minerva)
- CSR (Critical Safety Rate)
- LLM Usage Breakdown
- Pipeline Summary

---

# 🔍 Como validar no App Inspection (Android Studio)

Para visualizar os dados no Android Studio:

## Database Inspector

1. `View → Tool Windows → App Inspection`
2. Selecione o app rodando
3. Vá em **Database Inspector**
4. Abra `semantic.db`
5. Consulte a tabela `semantic_log`

Isso permite visualizar:

- entrada do usuário
- normalização
- intent detectada
- decisão do pipeline
- respostas individuais de cada LLM
- voto final e modo de votação

---

# 🔑 Configuração do Token Hugging Face (HF_API_KEY)

Este projeto utiliza um token privado da Hugging Face para acessar:

- Whisper (STT)
- Hugging Face Router (LLMs)

⚠️ O token **não deve ser versionado** no repositório.  
A configuração da `HF_API_KEY` deve ser feita localmente no ambiente do desenvolvedor.

A chave é disponibilizada apenas para o **time de desenvolvimento autorizado**.

Caso você não possua acesso ao token, solicite ao responsável técnico do projeto.
