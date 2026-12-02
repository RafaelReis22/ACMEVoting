# 🗳️ ACME Voting System: Specialist Sênior Edition

[![Java](https://img.shields.io/badge/Java-17%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apache-maven&logoColor=white)](https://maven.apache.org/)
[![Build Status](https://img.shields.io/github/actions/workflow/status/rafaelreis22/PooACMEVoting/maven-ci.yml?branch=main&style=for-the-badge&logo=github-actions&logoColor=white)](https://github.com/rafaelreis22/PooACMEVoting/actions)
[![Coverage](https://img.shields.io/badge/Coverage-100%25-brightgreen?style=for-the-badge)](https://github.com/rafaelreis22/PooACMEVoting/actions)

Este projeto representa uma reconstrução de alta performance e rigor arquitetural do sistema original ACME Voting. Desenvolvido com foco em **Clean Architecture**, **SOLID** e **Performance O(1)**, atendendo aos padrões mais exigentes de engenharia de software Java.

---

## 🏗️ Arquitetura de Referência (Clean Architecture)

O sistema foi estruturado seguindo camadas bem definidas para garantir baixo acoplamento e alta coesão, permitindo escalabilidade e facilidade de manutenção.

### Visão Geral dos Componentes

```mermaid
graph TD
    subgraph "Camada de Aplicação"
        CLI[VotingConsoleApp] --> Processors[File Processors]
        Web[WebServer · painel] --> Json[JSON da API]
    end

    subgraph "Camada de Domínio (Core)"
        Service[VotingService] --> Model[Domain Entities]
        Service --> Exceptions[Custom Exceptions]
        Results[ResultsService] --> Seats[SeatAllocator]
    end

    subgraph "Camada de Infraestrutura"
        Repo[InMemory Repositories] --> Keys[Composite Keys / O-1 Lookup]
        Logger[Logback / SLF4J]
    end

    CLI --> Service
    Web --> Service
    Web --> Results
    Service --> Repo
    Results --> Repo
```

---

## 🚀 Engenharia de Alta Performance (Elite Features)

### ⚡ Busca em Tempo Constante: O(1)
Diferente de sistemas acadêmicos que utilizam filtros em coleções ($O(N)$), este projeto implementa um motor de busca baseado em **records como chaves compostas**. Isso garante que a localização de um candidato ocorra em tempo constante, independentemente se a base possui 1.000 ou 1.000.000 de registros.

### 🛡️ Domínio Rico e Resiliente
As entidades de domínio (`Candidate` e `Party`) operam como agregadores que protegem suas próprias invariantes.
- **Validação Integrada**: Impossibilidade de estados inconsistentes (nomes vazios, números negativos).
- **Hierarquia de Exceções**: Uso de `VotingException` para fluxo de erro expressivo em vez de retornos booleanos genéricos.

### 📊 Fluxo de Dados (Data Pipeline)

```mermaid
sequenceDiagram
    participant User as Arquivo (input.txt)
    participant App as VotingConsoleApp
    participant Svc as VotingService
    participant Repo as InMemory Repository

    User->>App: Solicita Cadastro / Voto
    App->>Svc: Executa Comando de Domínio
    Svc->>Svc: Valida Regras de Negócio (Vereador vs Prefeito)
    alt Sucesso
        Svc->>Repo: Persiste em Mapa O(1)
        Repo-->>Svc: Confirmado
        Svc-->>App: Sucesso (201 Created)
    else Conflito
        Svc-->>App: EntityAlreadyExistsException
    end
    App->>User: Registra Saída (output.txt)
```

---

## 🗺️ Painel de apuração

![Painel de apuração com placar de prefeito, Câmara e mapa do RS](docs/painel.png)

Painel web para acompanhar o resultado município a município, no estilo dos
apuradores de 2026: placar de prefeito, divisão das cadeiras da Câmara e mapa
do Rio Grande do Sul pintado pelo partido que lidera em cada município.

```bash
mvn -q compile exec:java -Dexec.args="--web"   # http://localhost:8080
```

- **Dados de exemplo**: votos fictícios para os 496 municípios da malha do IBGE
  (`src/main/resources/demo/apuracao-exemplo.csv`). Para regerar, rode
  `python3 scripts/gerar_dados_exemplo.py geojs-43-mun.json` com o GeoJSON do
  [geodata-br](https://github.com/tbrugz/geodata-br).
- **Lançar votos** grava na memória pelo `VotingService`; o mapa e o placar se
  atualizam na hora.
- **Câmara**: quociente eleitoral + sobras por maiores médias (`SeatAllocator`),
  sem a cláusula de 80%/20% da lei atual. O painel usa 9 cadeiras para todos os
  municípios (o parâmetro `cadeiras` da API aceita de 1 a 55).

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/municipios?cadeiras=9` | Resumo de todos os municípios (líder, vantagem, maior bancada) |
| GET | `/api/municipios/{nome}?cadeiras=9` | Resultado completo de um município |
| POST | `/api/votos` | `{"numero": 10001, "municipio": "Gramado", "votos": 120}` |

<img src="docs/painel-celular.png" alt="Painel no celular" width="260">

---

## 📋 Especificações Técnicas e Decisões (ADRs)

### ADR-001: Separação de Prefeitos e Vereadores
A lógica de identificação foi encapsulada no modelo de domínio (`isMayor()`, `isCouncilor()`), centralizando a regra de negócio baseada no limite de identificação (10.000).

### ADR-002: Desacoplamento de I/O
O `VotingConsoleApp` atua como um adaptador CLI puro, garantindo que o `VotingService` não saiba nada sobre arquivos `.txt` ou `Scanner`, facilitando a migração para uma API REST no futuro.

### ADR-003: Painel web sem framework
O painel usa o `HttpServer` embutido no JDK e um front em HTML/CSS/JS puro servido do classpath, sem novas dependências no `pom.xml`. As requisições são atendidas uma por vez, o que dispensa sincronização nos repositórios em memória. Se o projeto ganhar persistência ou concorrência real, o próximo passo natural é Spring Boot.

---

## 🛠️ Guia do Desenvolvedor Specialist

### Build & Compilação
```bash
# Compilar projeto e baixar dependências
mvn clean compile
```

### Qualidade e Segurança
```bash
# Executar suíte de testes com JUnit 5 + AssertJ
mvn test
```

### Execução em Produção
```bash
# Executar a aplicação principal
mvn exec:java -Dexec.mainClass="com.acme.voting.app.Main"
```

### Execução via Docker (Containerização)
Para rodar o sistema de forma isolada e sem dependências locais:
```bash
# Construir a imagem
docker build -t acme-voting .

# Subir o painel em http://localhost:8080
docker run --rm -p 8080:8080 acme-voting
```

---

## 📄 Licença
Distribuído sob a licença MIT. Desenvolvido para demonstrar autoridade técnica em ecossistemas Java.
