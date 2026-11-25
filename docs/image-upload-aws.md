# Image upload AWS settings

The API signs browser `PUT` uploads to `it-goes/images/uploads/*`, verifies them with
`HeadObject`, and deletes abandoned uploads after seven days. `images.bucket` defaults
to `it-goes`. The AWS region comes from the standard SDK provider chain; the local
default profile is configured for `us-east-2`.

The browser sends `Content-Type` and `Cache-Control` with its signed `PUT` request.
The bucket CORS rule must allow `PUT` from the frontend origin and both headers.
The current rule allows `http://localhost:3000` with all request headers. Add the
production frontend origin when it is known.

The API identity needs these S3 permissions for the upload prefix:

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Action": ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"],
    "Resource": "arn:aws:s3:::it-goes/images/uploads/*"
  }]
}
```

Replace the `it-goes-s3-user` identity's `AmazonS3FullAccess` policy with a policy
scoped to those operations. The configured identity can access S3 but lacks IAM
permission to change its own policies, so this change needs an IAM administrator.
Keep S3 Block Public Access enabled and the existing CloudFront Origin Access
Control read policy in place.
