Feature: comments

  Scenario: create and delete comment twice
    * call read('classpath:kottage/users/admins/share.feature@signIn')
    * call read('share.feature@createEntry')
    * def serialNumber = response.serialNumber
    # POST /entries/{serialNumber}/comments as admin
    Given url baseUrl + '/entries/' + serialNumber + '/comments'
    When request {name: "admin", body: "new comment"}
    And method POST
    Then status 201
    And match response == {id: '#number', entrySerialNumber: '#(serialNumber)', name: 'admin', body: 'new comment', createdAt: '#string', hidden: false, author: {id: '#number', screenName: '#string'}}
    * def createdCommentAsAdmin = response
    # POST /entries/{serialNumber}/comments without user session
    * call read('classpath:kottage/users/share.feature@signOut')
    Given url baseUrl + '/entries/' + serialNumber + '/comments'
    When request {name: "Taro", body: "new comment"}
    And method POST
    Then status 201
    And match response == {id: '#number', entrySerialNumber: '#(serialNumber)', name: 'Taro', body: 'new comment', createdAt: '#string', hidden: false, author: '#notpresent'}
    * def createdCommentAsAnonymous = response
    # GET /entries/{serialNumber}/comments
    Given url baseUrl + '/entries/' + serialNumber + '/comments'
    And method GET
    Then status 200
    And match response.totalCount == 2
    And match response.items[*] contains createdCommentAsAdmin
    And match response.items[*] contains createdCommentAsAnonymous
    # GET /entries/{serialNumber}
    Given url baseUrl + '/entries/' + serialNumber
    And method GET
    Then status 200
    And match response.commentsTotalCount == 2
    # DELETE /entries/{serialNumber}/comments/{commentId}
    * call read('classpath:kottage/users/admins/share.feature@signIn')
    Given url baseUrl + '/entries/' + serialNumber + '/comments/' + createdCommentAsAdmin.id
    And method DELETE
    Then status 200
    # POST /entries/{serialNumber}/comments
    * call read('classpath:kottage/users/share.feature@signOut')
    Given url baseUrl + '/entries/' + serialNumber + '/comments'
    When request {name: "Taro", body: "new comment 2"}
    And method POST
    Then status 201
    And match response == {id: '#number', entrySerialNumber: '#(serialNumber)', name: 'Taro', body: 'new comment 2', createdAt: '#string', hidden: false, author: '#notpresent'}
    * def createdCommentAsAnonymous2 = response
    # GET /entries/{serialNumber}/comments
    Given url baseUrl + '/entries/' + serialNumber + '/comments'
    And method GET
    Then status 200
    And match response.totalCount == 2
    And match response.items[*] contains createdCommentAsAnonymous
    And match response.items[*] contains createdCommentAsAnonymous2

  Scenario: hide and show a comment
    * call read('classpath:kottage/users/admins/share.feature@signIn')
    * call read('share.feature@createEntry')
    * def entryUrl = baseUrl + '/entries/' + response.serialNumber
    * def commentsUrl = entryUrl + '/comments'
    Given url commentsUrl
    When request {name: "Taro", body: "visible comment"}
    And method POST
    Then status 201
    * def visibleId = response.id
    Given url commentsUrl
    When request {name: "Spammer", body: "spam comment"}
    And method POST
    Then status 201
    * def spamId = response.id
    # PATCH /entries/{serialNumber}/comments/{commentId} => hide
    Given url commentsUrl + '/' + spamId
    When request {hidden: true}
    And method PATCH
    Then status 200
    And match response contains {id: '#(spamId)', body: 'spam comment', hidden: true}
    # hiding twice is not an error
    When request {hidden: true}
    And method PATCH
    Then status 200
    # 404 when no such comment
    Given url commentsUrl + '/99999999'
    When request {hidden: true}
    And method PATCH
    Then status 404
    # admin can see the hidden comment
    Given url commentsUrl
    And method GET
    Then status 200
    And match response.totalCount == 2
    And match response.items[*] contains deep {id: '#(spamId)', hidden: true}
    # commentsTotalCount excludes the hidden comment even for admin
    Given url entryUrl
    And method GET
    Then status 200
    And match response.commentsTotalCount == 1
    Given url baseUrl + '/entries'
    And method GET
    Then status 200
    * def serialNumber = response.items[0].serialNumber
    And match entryUrl == baseUrl + '/entries/' + serialNumber
    And match response.items[0].commentsTotalCount == 1
    # anonymous user cannot see the hidden comment
    * call read('classpath:kottage/users/share.feature@signOut')
    Given url commentsUrl
    And method GET
    Then status 200
    And match response.totalCount == 1
    And match response.items[*].id == ['#(visibleId)']
    # anonymous user cannot show it
    Given url commentsUrl + '/' + spamId
    When request {hidden: false}
    And method PATCH
    Then status 401
    # PATCH /entries/{serialNumber}/comments/{commentId} => show
    * call read('classpath:kottage/users/admins/share.feature@signIn')
    Given url commentsUrl + '/' + spamId
    When request {hidden: false}
    And method PATCH
    Then status 200
    And match response.hidden == false
    * call read('classpath:kottage/users/share.feature@signOut')
    Given url commentsUrl
    And method GET
    Then status 200
    And match response.totalCount == 2
    And match response.items[*].id contains spamId

  Scenario: create comment to not exist entry
    * call read('classpath:kottage/users/admins/share.feature@signIn')
    # GET /entries/{serialNumber}/comments
    Given url baseUrl + '/entries/99999999/comments'
    And method GET
    Then status 404
    # POST /entries/{serialNumber}/comments
    Given url baseUrl + '/entries/9999999/comments'
    When request {name: 'Taro', body: "new comment"}
    And method POST
    Then status 403
    * configure headers = { 'X-CSRF-Token': '#(responseHeaders["X-CSRF-Token"])', Origin: '#(origin)' }
    When request {name: 'Taro', body: "new comment"}
    And method POST
    Then status 404
