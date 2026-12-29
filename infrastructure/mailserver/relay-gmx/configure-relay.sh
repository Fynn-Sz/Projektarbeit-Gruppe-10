#!/bin/bash
set -euo pipefail

echo "=== Gruppe 10 - SMTP Relay einrichten ==="

postconf -M 'gmx/unix=gmx unix - - n - - smtp'

postconf -P 'gmx/unix/syslog_name=postfix/gmx'
postconf -P 'gmx/unix/smtp_sasl_auth_enable=yes'
postconf -P 'gmx/unix/smtp_sasl_password_maps=texthash:/run/secrets/relay_password'
postconf -P 'gmx/unix/smtp_sasl_security_options=noanonymous'
postconf -P 'gmx/unix/smtp_sasl_tls_security_options=noanonymous'

postconf -P 'gmx/unix/smtp_tls_security_level=secure'
postconf -P 'gmx/unix/smtp_tls_secure_cert_match=nexthop'
postconf -P 'gmx/unix/smtp_tls_CAfile=/etc/ssl/certs/ca-certificates.crt'

postconf -P 'gmx/unix/smtp_generic_maps=pcre:/etc/gruppe10-relay/generic.pcre'

postconf -e 'transport_maps = pcre:/etc/gruppe10-relay/transport.pcre'

postconf -e 'default_transport = error:5.7.1 Externer Versand nicht freigegeben'
postconf -e 'relay_transport = error:5.7.1 Relay nicht freigegeben'

echo "OK: Relay-Transport konfiguriert."

echo "=== Zugriffsbeschraenkungen einrichten ==="

postconf -e 'smtpd_restriction_classes = gruppe10_test_sender'

postconf -e 'gruppe10_test_sender = check_sasl_access pcre:/etc/gruppe10-relay/login.pcre, check_sender_access pcre:/etc/gruppe10-relay/senders.pcre, permit_sasl_authenticated, reject'


postconf -e 'gruppe10_relay_rules = check_recipient_access pcre:/etc/gruppe10-relay/recipients.pcre, permit_sasl_authenticated, reject'

for SERVICE in submission submissions; do
    postconf -P "${SERVICE}/inet/smtpd_relay_restrictions=\$gruppe10_relay_rules"
done

echo "OK: Zugriffsbeschraenkungen eingerichtet."

postconf -P 'smtpd/pass/smtpd_relay_restrictions=reject_unauth_destination'

echo "OK: SMTP-Relay auf Port 25 eingeschraenkt."
