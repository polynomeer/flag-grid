# ADR-011: Use Presigned S3 URLs for Production Attachment Transfer

## Status
Accepted

## Date
2026-08-25

## Context
- 운영 환경에서 대용량 첨부를 애플리케이션 서버가 직접 중계하면 메모리, 대역폭, 응답 시간 비용이 커집니다.
- 설계서도 브라우저가 격리 버킷에 직접 업로드하고, 서버는 검증과 메타데이터 완료 처리에 집중하는 흐름을 전제로 합니다.
- 로컬 개발 환경에서는 단순한 서버 경유 업로드가 더 실용적입니다.

## Decision
- 운영용 S3 provider는 Presigned PUT/GET URL 기반 직접 전송을 사용합니다.
- 서버는 업로드 세션을 발급하고, 클라이언트는 `uploadUrl`로 업로드한 뒤 `completionUrl`로 메타데이터를 완료합니다.
- 완료 시 서버는 S3 `headObject`로 크기와 콘텐츠 타입을 검증합니다.
- 다운로드도 Presigned GET URL을 발급해 짧은 만료시간 안에서 직접 전송합니다.

## Consequences
### Positive
- 애플리케이션 서버가 파일 바이트를 중계하지 않아도 됩니다.
- 대용량 첨부에서 서버 자원 부담을 줄일 수 있습니다.
- 로컬과 운영 환경이 같은 유스케이스를 유지하면서 전송 경로만 다르게 가져갈 수 있습니다.

### Negative
- 클라이언트가 provider별 업로드 계약을 따라야 합니다.
- CORS, 버킷 정책, Presigner 설정 같은 운영 구성이 추가됩니다.
- 현재 구현은 완료 검증에 `headObject`를 사용하므로 추가 해시 검증은 후속 작업입니다.

## Follow-up
- S3 버킷 CORS와 최소 권한 정책 문서를 운영 가이드에 추가합니다.
- 악성코드 검사와 해시 검증이 필요해지면 업로드 완료 후 비동기 파이프라인을 붙입니다.
