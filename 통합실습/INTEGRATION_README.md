# 최신 원본으로 갱신한 통합실습

2026-12-01 / 기준 커밋 `03508c1b81ef28de89621cabd4509da595956804`

## 구성
GitHub main의 `src/UI`, `src/server`, `src/GameLogic`과 데이터·이미지를 그대로 복사했다.
게임 로직·서버·UI 소스는 수정하지 않았다. 통합용 pom.xml·실행 스크립트·검사 코드는 별도 보조 파일이다.
기존 통합실습의 오래된 검사 결과를 이번 결과로 재사용하지 않는다.

## IntelliJ 실행 순서
1. 이 폴더 바로 아래 `pom.xml`을 프로젝트로 열고 Maven 불러오기를 완료한다.
2. 프로젝트 SDK를 JDK 21 이상으로 설정한다.
3. `src/server/ServerMain.java`의 main을 실행한다. 기본 포트는 9999이다.
4. `src/UI/ClientMain.java` 실행 설정을 두 개 만든다.
   - ClientMain-A: 프로그램 인수 `localhost 9999 A`
   - ClientMain-B: 프로그램 인수 `localhost 9999 B`
5. 서로 다른 두 실행 설정을 각각 실행한다. 서버는 계속 켜 둔다.
6. A에서 방 만들기 → B에서 새로고침·입장 → 양쪽 준비 → 선 선택 → 손패 클릭 순서로 진행한다.

## 최신 UI에서 연결된 기능
- 서비스패 클릭은 SERVICE 요청을 보낸다.
- 점수 객체의 total을 읽어 내 점수·상대 점수·고스톱 창에 표시한다.
- 흔들기 선택, 조건 충족 시 폭탄 제출, 폭탄 뒤집기 기회 클릭이 연결되어 있다.
- 정산의 주요 항목을 한글로 표시한다.

## 이번 갱신에서 제외한 네 가지
상대에게 채팅 전달, 닉네임 변경, 30초 카운트다운 표시, 선결정 카드 앞면 표시는 수정하지 않았다.
서버의 선택 제한은 30초이므로 양쪽 창을 확인하며 진행한다.

## 검사 방법과 범위
`build.ps1`로 컴파일 후 `run.ps1 -Mode check`로 로직·TCP 검사를 실행한다.
화면 검사는 `integration-tests/gsg/client/ui/LatestUiCheck.java`의 main이다.
화면 검사는 자동 입력을 사용하며 검사 중 생성된 창은 종료 시 닫힌다.
검사 결과는 integration-results에 기록한다. 컴파일만으로 전체 기능이 검증되는 것은 아니다.
특수 행동의 모든 화면 상황, 실제 30초 경과, 원격 두 PC 접속은 별도 확인이 필요하다.

## 원본 보존 확인
`verify-originals.ps1`은 original-source-manifest.json의 SHA-256과 원본 파일을 대조한다.
