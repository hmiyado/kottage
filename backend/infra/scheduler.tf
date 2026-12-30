# 保存から90日を過ぎたコメント投稿者のIPアドレスを毎日空にする。
#
# EventBridge SchedulerがアプリLambdaのエイリアスを直接呼び出し、Lambda Web Adapterが
# それを POST /events（DockerfileのAWS_LWA_PASS_THROUGH_PATH）としてアプリに渡す。

resource "aws_iam_role" "kottage_scheduler" {
  name = "kottage_scheduler"
  assume_role_policy = jsonencode({
    Version = "2012-10-17",
    Statement = [
      {
        Effect    = "Allow",
        Principal = { Service = "scheduler.amazonaws.com" },
        Action    = "sts:AssumeRole",
        Condition = {
          StringEquals = {
            "aws:SourceAccount" = data.aws_caller_identity.scheduler.account_id
          }
        }
      }
    ]
  })

  tags = {
    Name    = "kottage_scheduler"
    Service = "kottage"
  }
}

data "aws_caller_identity" "scheduler" {}

resource "aws_iam_role_policy" "kottage_scheduler_invoke" {
  name = "kottage_scheduler_invoke"
  role = aws_iam_role.kottage_scheduler.id
  policy = jsonencode({
    Version = "2012-10-17",
    Statement = [
      {
        Effect   = "Allow",
        Action   = "lambda:InvokeFunction",
        Resource = aws_lambda_alias.kottage_app_live.arn
      }
    ]
  })
}

resource "aws_scheduler_schedule" "clear_expired_comment_ip_addresses" {
  name                         = "kottage_clear_expired_comment_ip_addresses"
  schedule_expression          = "cron(0 4 * * ? *)"
  schedule_expression_timezone = "Asia/Tokyo"

  flexible_time_window {
    mode = "OFF"
  }

  target {
    arn      = aws_lambda_alias.kottage_app_live.arn
    role_arn = aws_iam_role.kottage_scheduler.arn
    # taskはScheduledEvents.ktのTASK_CLEAR_EXPIRED_COMMENT_IP_ADDRESSESと一致させる。
    input = jsonencode({ task = "clearExpiredCommentIpAddresses" })
  }
}
